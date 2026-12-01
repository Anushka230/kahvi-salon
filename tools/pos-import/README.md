# POS history import

Loads the salon's Excel exports into the `pos_*` tables (Flyway migration `V13__pos_history_import.sql`).
The merchant dashboard reads them through `/api/admin/pos/*`.

```
Excel -> transform/validate -> one DB transaction -> reconciliation vs. the Excel files -> commit
```

## Files

| Excel file | Goes to |
|---|---|
| `Kahvi Salon Appointment data .xlsx` | `pos_appointment`, `pos_customer`, `pos_stylist`, `pos_appointment_stylist/_service/_slot` |
| `KahviSalonCallLog.xlsx` | `pos_call_log` |
| `KahviSalonServicesForDateByStylist/ByHour/ByCustomer.xlsx` | `pos_service_line` (the only files with payment data) |

## Run

```bash
pip install -r requirements.txt
export KAHVI_PG_DSN="postgresql://user:password@host:5432/dbname?sslmode=require"   # never pass it on the command line
python import_pos.py --dir /path/to/xlsx-folder            # dry run: loads, checks, rolls back
python import_pos.py --dir /path/to/xlsx-folder --apply    # commits
```

The backend must have started once against that database first so Flyway has created the tables.

## Safety

* Dry run by default; `--apply` is required to commit.
* Single transaction. If any reconciliation check differs from the Excel counts, everything is rolled back.
* Each file's SHA-256 is recorded in `pos_import_batch`; the same file is skipped on re-run. Row-level unique keys
  and `ON CONFLICT DO NOTHING` back that up. A changed export loads only rows that are new.
* Existing app tables (`customers`, `appointments`, `payments`, ...) are never touched.
* Output contains counts only, no names or phone numbers.

## Cleaning rules

* Stylists: `Fabiola Gonzales` is merged into `Fabiola Gonzalez` (explicit alias table in the script). Comma-separated
  stylist lists become one link per stylist.
* Customers are keyed by a valid 10-digit phone; with no valid phone they are keyed by name and not merged with anyone.
* Appointment rows are time slots; they are folded into one appointment per `AppointmentId` (earliest slot = start time).
* Call-log rows with no usable number (PRIVATE, OUT-OF-AREA) are kept with a label. `Line` values `?1`/`C1` become `1`.
  The `1899-01-01` "never visited" placeholder becomes NULL.
* Lunch / "CLOSED" placeholder rows in the service-line extracts are flagged `is_blocked` and hidden by default.
* Dates and times are kept exactly as in the files (salon-local wall clock, no timezone shifting).

## Known data limits

* The three `ServicesForDate...` files hold only 60 rows each and carry no appointment date, so they cannot be linked to
  appointments. Their payments are shown as samples and **no revenue totals are computed** from them.
