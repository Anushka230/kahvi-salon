#!/usr/bin/env python3
"""Import the salon's POS Excel exports into the pos_* tables (migration V13).

    Excel files -> extract -> transform/validate -> one DB transaction -> reconciliation check -> commit

Safe by default:
  * DRY RUN unless --apply is given (everything runs, then the transaction is rolled back).
  * One transaction for all files; any validation or reconciliation mismatch rolls everything back.
  * A file (by SHA-256) can never be imported twice; row-level natural keys + ON CONFLICT DO NOTHING back that up.
  * Existing application tables (customers, appointments, payments, ...) are never read or written.
  * Only counts are printed: no customer names, phones or other personal data reach the console or logs.

Usage:
    set KAHVI_PG_DSN=postgresql://user:password@host:5432/dbname?sslmode=require
    python import_pos.py --dir "C:/Users/me/Downloads"            # dry run
    python import_pos.py --dir "C:/Users/me/Downloads" --apply    # really load
Requires: pip install -r requirements.txt
"""
from __future__ import annotations

import argparse
import hashlib
import os
import re
import sys
from collections import Counter
from dataclasses import dataclass, field
from datetime import date, datetime, time
from decimal import Decimal, InvalidOperation
from pathlib import Path

import pandas as pd
import psycopg

# Spelling variants that are known to be the same person. Deliberately explicit: never fuzzy-merge people.
STYLIST_ALIASES = {"Fabiola Gonzales": "Fabiola Gonzalez"}
VALID_STATUSES = {"Close", "Open", "Progress", "Cancel"}
BLOCKED_NAME = re.compile(r"^\s*\*|CLOSED|LUNCH|BREAK|HOLIDAY|^[\W_]*$", re.IGNORECASE)   # "*** LUNCH ***", "BREAKFAST BREAK", "4TH OF JULY! CLOSED", "."

LINE_SOURCES = {
    "SERVICES_BY_STYLIST": "KahviSalonServicesForDateByStylist.xlsx",
    "SERVICES_BY_HOUR": "KahviSalonServicesForDateByHour.xlsx",
    "SERVICES_BY_CUSTOMER": "KahviSalonServicesForDateByCustomer.xlsx",
}


# ----------------------------------------------------------------------------------------------- helpers
def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def clean(v) -> str | None:
    """Excel cell -> stripped str, with None / NaN / the literal 'NULL' mapped to None."""
    if v is None or (isinstance(v, float) and pd.isna(v)):
        return None
    s = re.sub(r"\s+", " ", str(v)).strip()
    return None if s == "" or s.upper() == "NULL" or s == "NaT" else s


def phone_digits(v, *, strict: bool) -> str | None:
    """Digits only. strict=True (customer identity): must be a valid 10-digit US number, else None.
    strict=False (caller-ID in the call log): keep any 7-15 digit value."""
    s = clean(v)
    if not s:
        return None
    d = re.sub(r"\D", "", s)
    if strict:
        if len(d) == 11 and d.startswith("1"):
            d = d[1:]
        return d if len(d) == 10 else None
    return d if 7 <= len(d) <= 15 else None


def to_time(v) -> time | None:
    s = clean(v)
    if not s:
        return None
    if isinstance(v, time):
        return v
    return datetime.strptime(s[:8], "%H:%M:%S").time()


def to_datetime(v) -> datetime | None:
    s = clean(v)
    if not s:
        return None
    ts = pd.to_datetime(s, errors="coerce")
    return None if pd.isna(ts) else ts.to_pydatetime()


def to_money(v) -> Decimal | None:
    s = clean(v)
    if s is None:
        return None
    try:
        d = Decimal(s)
    except InvalidOperation:
        return None
    return d if d >= 0 else None


def canonical_stylist(raw: str) -> str:
    n = re.sub(r"\s+", " ", raw).strip()
    return STYLIST_ALIASES.get(n, n)


def read_sheet(path: Path) -> pd.DataFrame:
    return pd.read_excel(path, dtype=str, keep_default_na=False, na_values=[])


@dataclass
class Report:
    lines: list[str] = field(default_factory=list)
    failures: list[str] = field(default_factory=list)

    def info(self, msg: str) -> None:
        self.lines.append(msg)
        print(msg)

    def check(self, label: str, expected, actual) -> None:
        ok = expected == actual
        self.info(f"  [{'OK ' if ok else 'FAIL'}] {label}: excel={expected} db={actual}")
        if not ok:
            self.failures.append(label)


# ------------------------------------------------------------------------------------- transformations
@dataclass
class AppointmentData:
    customers: dict[str, tuple[str, str | None]]            # key -> (name, phone)
    appointments: dict[int, dict]                            # id -> fields
    stylists: dict[int, set[str]]
    services: dict[int, set[str]]
    slots: set[tuple[int, time]]
    rows_read: int
    rows_skipped: int
    notes: Counter


def transform_appointments(df: pd.DataFrame) -> AppointmentData:
    required = ["AppointmentId", "Customer Name", "Phone", "Employee Name", "Status", "Date", "Time", "Services"]
    missing = [c for c in required if c not in df.columns]
    if missing:
        sys.exit(f"Appointment file is missing columns: {missing}")
    notes: Counter = Counter()
    appts: dict[int, dict] = {}
    stylists: dict[int, set[str]] = {}
    services: dict[int, set[str]] = {}
    slots: set[tuple[int, time]] = set()
    name_votes: dict[str, Counter] = {}
    skipped = 0
    for r in df.itertuples(index=False):
        try:
            appt_id = int(clean(r[0]))
            appt_date = to_datetime(r[5]).date()
            slot = to_time(r[6])
        except (TypeError, ValueError, AttributeError):
            skipped += 1
            notes["row skipped: bad id/date/time"] += 1
            continue
        status = clean(r[4])
        name = clean(r[1])
        emp = clean(r[3])
        svc = clean(r[7])
        if status not in VALID_STATUSES or not name or not emp or not svc or slot is None:
            skipped += 1
            notes["row skipped: missing/invalid status, name, stylist, service or time"] += 1
            continue
        phone = phone_digits(r[2], strict=True)
        if clean(r[2]) and not phone:
            notes["invalid phone treated as missing"] += 1
        if not clean(r[2]):
            notes["no phone in export"] += 1
        key = f"P:{phone}" if phone else f"N:{name.upper()}"
        name_votes.setdefault(key, Counter())[name] += 1
        a = appts.get(appt_id)
        if a is None:
            a = appts[appt_id] = {"key": key, "date": appt_date, "start": slot, "status": status, "slots": set()}
        else:
            for field_name, value in (("key", key), ("date", appt_date), ("status", status)):
                if a[field_name] != value:
                    notes[f"appointment rows disagree on {field_name} (first value kept)"] += 1
            a["start"] = min(a["start"], slot)
        a["slots"].add(slot)
        slots.add((appt_id, slot))
        stylists.setdefault(appt_id, set()).update(canonical_stylist(s) for s in emp.split(",") if s.strip())
        services.setdefault(appt_id, set()).update(s.strip() for s in svc.split(", ") if s.strip())
    customers: dict[str, tuple[str, str | None]] = {}
    for key, votes in name_votes.items():
        if len(votes) > 1:
            notes["customers whose phone has several spellings of the name (most common kept)"] += 1
        customers[key] = (votes.most_common(1)[0][0], key[2:] if key.startswith("P:") else None)
    return AppointmentData(customers, appts, stylists, services, slots, len(df), skipped, notes)


def transform_call_log(df: pd.DataFrame):
    required = ["CustomerId", "Line", "TheDate", "Phone", "FullName", "TotalVisits", "LastVisit", "FirstName", "LastName"]
    missing = [c for c in required if c not in df.columns]
    if missing:
        sys.exit(f"Call log is missing columns: {missing}")
    notes: Counter = Counter()
    rows: dict[tuple, tuple] = {}
    skipped = 0
    for r in df.itertuples(index=False):
        called = to_datetime(r.TheDate)
        phone = phone_digits(r.Phone, strict=False)
        label = None
        if phone is None:
            label = (clean(r.Phone) or "UNKNOWN").upper()[:30]
            notes["calls without a usable number kept with a label (PRIVATE, OUT-OF-AREA, ...)"] += 1
        if called is None:
            skipped += 1
            notes["row skipped: bad date"] += 1
            continue
        line = clean(r.Line) or "1"
        if not line.isdigit():
            notes["non-numeric line normalised to '1'"] += 1
            line = "1"
        name = clean(r.FullName)
        if name:
            name = re.sub(r"^\[V\]", "", name).strip()
            if not name or name.lower().startswith("not availabl"):
                name = None
        ref = clean(r.CustomerId)
        visits = clean(r.TotalVisits)
        last = to_datetime(r.LastVisit)
        if last is not None and last.year < 1900:
            last = None
        key = (called, phone or label, line)
        if key in rows:
            skipped += 1
            notes["duplicate call (same time, phone, line) skipped"] += 1
            continue
        rows[key] = (called, line, phone, label, name, int(ref) if ref else None, int(float(visits)) if visits else None,
                     last, clean(r.FirstName), clean(r.LastName))
    return list(rows.values()), len(df), skipped, notes


def transform_lines(df: pd.DataFrame, source: str):
    cols = ["StartTime", "EndTime", "ServiceName", "StylistName", "CustomerName", "CellPhone", "IsWalkin",
            "AppointmentStatus", "InvoiceId", "PayType", "PayAmount", "TipAmount", "PayDate", "AptCreateDate"]
    missing = [c for c in cols if c not in df.columns]
    if missing:
        sys.exit(f"{source} file is missing columns: {missing}")
    notes: Counter = Counter()
    out = []
    skipped = 0
    for r in df[cols].itertuples(index=False):
        service, status = clean(r[2]), clean(r[7])
        if not service or status not in VALID_STATUSES:
            skipped += 1
            notes["row skipped: missing service or invalid status"] += 1
            continue
        natural = hashlib.sha256("|".join("" if clean(v) is None else str(clean(v)) for v in r).encode()).hexdigest()
        name = clean(r[4])
        blocked = bool(name and BLOCKED_NAME.search(name))
        if blocked:
            notes["lunch/closed placeholder rows flagged"] += 1
        phone = phone_digits(r[5], strict=True)
        stylist = clean(r[3])
        out.append(dict(natural=natural, start=to_time(r[0]), end=to_time(r[1]), service=service,
                        stylist=canonical_stylist(stylist) if stylist else None, customer=name, phone=phone,
                        walkin=clean(r[6]) == "1", blocked=blocked, status=status, invoice=clean(r[8]),
                        pay_type=clean(r[9]), amount=to_money(r[10]), tip=to_money(r[11]),
                        paid_at=to_datetime(r[12]), created=to_datetime(r[13])))
    return out, len(df), skipped, notes


# ------------------------------------------------------------------------------------------------- loading
def register_batch(cur, source: str, path: Path, digest: str, read: int, loaded: int, skipped: int, notes: Counter) -> int:
    summary = "; ".join(f"{k}: {v}" for k, v in sorted(notes.items()))[:2000] or None
    cur.execute(
        "INSERT INTO pos_import_batch (source, file_name, file_sha256, rows_read, rows_loaded, rows_skipped, notes) "
        "VALUES (%s,%s,%s,%s,%s,%s,%s) RETURNING id", (source, path.name.strip(), digest, read, loaded, skipped, summary))
    return cur.fetchone()[0]


def already_imported(cur, digest: str) -> bool:
    cur.execute("SELECT 1 FROM pos_import_batch WHERE file_sha256 = %s", (digest,))
    return cur.fetchone() is not None


def ensure_stylists(cur, names: set[str]) -> dict[str, int]:
    cur.executemany("INSERT INTO pos_stylist (name) VALUES (%s) ON CONFLICT (name) DO NOTHING", [(n,) for n in sorted(names)])
    cur.execute("SELECT name, id FROM pos_stylist")
    ids = dict(cur.fetchall())
    for raw, canon in STYLIST_ALIASES.items():
        if canon in ids:
            cur.execute("INSERT INTO pos_stylist_alias (raw_name, stylist_id) VALUES (%s,%s) ON CONFLICT DO NOTHING",
                        (raw, ids[canon]))
    return ids


def load_appointments(cur, data: AppointmentData, path: Path, digest: str, rep: Report) -> None:
    batch = register_batch(cur, "APPOINTMENTS", path, digest, data.rows_read, len(data.appointments), data.rows_skipped, data.notes)
    stylist_ids = ensure_stylists(cur, {s for v in data.stylists.values() for s in v})
    cur.executemany("INSERT INTO pos_customer (customer_key, full_name, phone) VALUES (%s,%s,%s) ON CONFLICT (customer_key) DO NOTHING",
                    [(k, n, p) for k, (n, p) in data.customers.items()])
    cur.execute("SELECT customer_key, id FROM pos_customer")
    cust_ids = dict(cur.fetchall())
    cur.executemany(
        "INSERT INTO pos_appointment (id, customer_id, appt_date, start_time, slot_count, status, batch_id) "
        "VALUES (%s,%s,%s,%s,%s,%s,%s) ON CONFLICT (id) DO NOTHING",
        [(i, cust_ids[a["key"]], a["date"], a["start"], len(a["slots"]), a["status"], batch) for i, a in data.appointments.items()])
    cur.executemany("INSERT INTO pos_appointment_stylist VALUES (%s,%s) ON CONFLICT DO NOTHING",
                    [(i, stylist_ids[s]) for i, ss in data.stylists.items() for s in ss])
    cur.executemany("INSERT INTO pos_appointment_service VALUES (%s,%s) ON CONFLICT DO NOTHING",
                    [(i, s) for i, ss in data.services.items() for s in ss])
    cur.executemany("INSERT INTO pos_appointment_slot VALUES (%s,%s) ON CONFLICT DO NOTHING", sorted(data.slots))

    rep.info("Reconciliation: appointments")
    by_status = Counter(a["status"] for a in data.appointments.values())
    cur.execute("SELECT count(*) FROM pos_appointment WHERE batch_id=%s", (batch,))
    rep.check("appointments", len(data.appointments), cur.fetchone()[0])
    cur.execute("SELECT count(*) FROM pos_appointment_slot s JOIN pos_appointment a ON a.id=s.appointment_id WHERE a.batch_id=%s", (batch,))
    rep.check("time slots", len(data.slots), cur.fetchone()[0])
    cur.execute("SELECT count(*) FROM pos_appointment_service s JOIN pos_appointment a ON a.id=s.appointment_id WHERE a.batch_id=%s", (batch,))
    rep.check("appointment-service links", sum(len(v) for v in data.services.values()), cur.fetchone()[0])
    cur.execute("SELECT count(*) FROM pos_appointment_stylist s JOIN pos_appointment a ON a.id=s.appointment_id WHERE a.batch_id=%s", (batch,))
    rep.check("appointment-stylist links", sum(len(v) for v in data.stylists.values()), cur.fetchone()[0])
    cur.execute("SELECT status, count(*) FROM pos_appointment WHERE batch_id=%s GROUP BY status", (batch,))
    rep.check("appointments by status", dict(by_status), dict(cur.fetchall()))
    cur.execute("SELECT min(appt_date), max(appt_date) FROM pos_appointment WHERE batch_id=%s", (batch,))
    dates = [a["date"] for a in data.appointments.values()]
    rep.check("date range", (min(dates), max(dates)), cur.fetchone())
    cur.execute("SELECT count(DISTINCT customer_id) FROM pos_appointment WHERE batch_id=%s", (batch,))
    rep.check("customers with appointments", len({a["key"] for a in data.appointments.values()}), cur.fetchone()[0])
    rep.check("every appointment has a stylist and a service",
              (len(data.appointments), len(data.appointments)), (len(data.stylists), len(data.services)))


def load_call_log(cur, rows, read: int, skipped: int, notes: Counter, path: Path, digest: str, rep: Report) -> None:
    batch = register_batch(cur, "CALL_LOG", path, digest, read, len(rows), skipped, notes)
    cur.executemany(
        "INSERT INTO pos_call_log (called_at, line, phone, phone_label, caller_name, pos_customer_ref, total_visits, last_visit, first_name, last_name, batch_id) "
        "VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s) ON CONFLICT DO NOTHING",
        [r + (batch,) for r in rows])
    rep.info("Reconciliation: call log")
    cur.execute("SELECT count(*), min(called_at), max(called_at) FROM pos_call_log WHERE batch_id=%s", (batch,))
    n, lo, hi = cur.fetchone()
    rep.check("call records", len(rows), n)
    rep.check("call date range", (min(r[0] for r in rows), max(r[0] for r in rows)), (lo, hi))
    cur.execute("SELECT count(DISTINCT phone) FROM pos_call_log WHERE batch_id=%s", (batch,))
    rep.check("distinct caller numbers", len({r[2] for r in rows if r[2]}), cur.fetchone()[0])
    cur.execute("SELECT count(*) FROM pos_call_log WHERE batch_id=%s AND phone IS NULL", (batch,))
    rep.check("calls without a number", sum(1 for r in rows if r[2] is None), cur.fetchone()[0])


def load_lines(cur, source: str, rows, read: int, skipped: int, notes: Counter, path: Path, digest: str, rep: Report) -> None:
    stylist_ids = ensure_stylists(cur, {r["stylist"] for r in rows if r["stylist"]})
    unique = {r["natural"]: r for r in rows}
    if len(unique) < len(rows):
        notes["identical rows inside the file loaded once"] += len(rows) - len(unique)
    cur.execute("SELECT natural_key FROM pos_service_line")
    existing = {k.strip() for (k,) in cur.fetchall()}
    fresh = [r for k, r in unique.items() if k not in existing]
    if len(fresh) < len(unique):
        notes["rows already loaded from another extract skipped"] += len(unique) - len(fresh)
    batch = register_batch(cur, source, path, digest, read, len(fresh), skipped + (len(rows) - len(fresh)), notes)
    cur.executemany(
        "INSERT INTO pos_service_line (natural_key, source, start_time, end_time, service_name, stylist_id, customer_name, phone, "
        "is_walkin, is_blocked, status, invoice_id, pay_type, pay_amount, tip_amount, paid_at, created_at_pos, batch_id) "
        "VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s) ON CONFLICT (natural_key) DO NOTHING",
        [(r["natural"], source, r["start"], r["end"], r["service"], stylist_ids.get(r["stylist"]), r["customer"], r["phone"],
          r["walkin"], r["blocked"], r["status"], r["invoice"], r["pay_type"], r["amount"], r["tip"], r["paid_at"], r["created"], batch)
         for r in fresh])
    rep.info(f"Reconciliation: {source}")
    cur.execute("SELECT count(*), coalesce(sum(pay_amount),0) FROM pos_service_line WHERE batch_id=%s", (batch,))
    n, total = cur.fetchone()
    rep.check("service lines", len(fresh), n)
    rep.check("sum of pay_amount", sum((r["amount"] or Decimal(0)) for r in fresh), total)


# ----------------------------------------------------------------------------------------------- main
def find(dir_: Path, pattern: str) -> Path:
    hits = sorted(p for p in dir_.glob("*.xlsx") if re.search(pattern, p.name, re.IGNORECASE) and not p.name.startswith("~$"))
    if not hits:
        sys.exit(f"No file matching /{pattern}/ in {dir_}")
    return hits[0]


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dir", required=True, type=Path, help="folder holding the five .xlsx files")
    ap.add_argument("--apply", action="store_true", help="commit the import (default: dry run, rolled back)")
    args = ap.parse_args()
    dsn = os.environ.get("KAHVI_PG_DSN")
    if not dsn:
        sys.exit("Set KAHVI_PG_DSN (postgresql://user:password@host:port/db) in the environment; it is never read from the command line.")

    files = {
        "APPOINTMENTS": find(args.dir, r"Appointment\s*data"),
        "CALL_LOG": find(args.dir, r"CallLog"),
        **{src: find(args.dir, re.escape(name.replace(".xlsx", ""))) for src, name in LINE_SOURCES.items()},
    }
    rep = Report()
    rep.info(f"Mode: {'APPLY (will commit)' if args.apply else 'DRY RUN (will roll back)'}")
    digests = {src: sha256(p) for src, p in files.items()}

    # Transform everything first (no DB involved) so that a bad file fails before we touch the database.
    appt = transform_appointments(read_sheet(files["APPOINTMENTS"]))
    calls = transform_call_log(read_sheet(files["CALL_LOG"]))
    lines = {src: transform_lines(read_sheet(files[src]), src) for src in LINE_SOURCES}
    rep.info(f"Appointments: {appt.rows_read} rows -> {len(appt.appointments)} appointments, {len(appt.customers)} customers, skipped {appt.rows_skipped}")
    rep.info(f"Call log: {calls[1]} rows -> {len(calls[0])} calls, skipped {calls[2]}")
    for src, (rows, read, skipped, _) in lines.items():
        rep.info(f"{src}: {read} rows -> {len(rows)} lines, skipped {skipped}")
    for label, notes in [("appointments", appt.notes), ("call log", calls[3])] + [(s, v[3]) for s, v in lines.items()]:
        for k, v in sorted(notes.items()):
            rep.info(f"  note [{label}] {k}: {v}")

    with psycopg.connect(dsn, autocommit=False) as conn:
        with conn.cursor() as cur:
            skip = {src for src, d in digests.items() if already_imported(cur, d)}
            for src in sorted(skip):
                rep.info(f"SKIP {src}: this exact file was already imported")
            if "APPOINTMENTS" not in skip:
                load_appointments(cur, appt, files["APPOINTMENTS"], digests["APPOINTMENTS"], rep)
            if "CALL_LOG" not in skip:
                load_call_log(cur, calls[0], calls[1], calls[2], calls[3], files["CALL_LOG"], digests["CALL_LOG"], rep)
            for src, (rows, read, skipped, notes) in lines.items():
                if src not in skip:
                    load_lines(cur, src, rows, read, skipped, notes, files[src], digests[src], rep)
        if rep.failures:
            conn.rollback()
            print(f"\nRECONCILIATION FAILED ({len(rep.failures)}): rolled back, nothing was written.")
            return 1
        if args.apply:
            conn.commit()
            print("\nCommitted. All reconciliation checks passed.")
        else:
            conn.rollback()
            print("\nDry run complete: all checks passed, nothing was written. Re-run with --apply to load.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
