package com.kahvi.salon.pos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.pos.ImportDtos.Issue;
import com.kahvi.salon.pos.ImportDtos.Preview;
import com.kahvi.salon.pos.ImportDtos.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Excel upload for the salon's POS history: upload -> preview (nothing is written to the history tables) -> confirm.
 *
 * <ul>
 *   <li>Writes only the {@code pos_*} tables. The live appointments, customers and payments tables are never touched,
 *       so an import cannot create a booking or a payment.</li>
 *   <li>A file (SHA-256) can be imported once. Rows that already exist are counted as duplicates and are never changed,
 *       so nothing already in the database is overwritten.</li>
 *   <li>Previews and imports run the same code on the same bytes; the file waits in {@code pos_import_job} until it is confirmed.</li>
 *   <li>Nothing personal is logged: only counts reach the log.</li>
 * </ul>
 */
@Service
public class PosImportService {
    private static final Logger log = LoggerFactory.getLogger(PosImportService.class);

    private static final Set<String> STATUSES = Set.of("Close", "Open", "Progress", "Cancel");
    /** Spelling variants known to be one person. Explicit on purpose: people are never fuzzy-merged. */
    private static final Map<String, String> ALIASES = Map.of("Fabiola Gonzales", "Fabiola Gonzalez");
    private static final Pattern BLOCKED = Pattern.compile("^\\s*\\*|CLOSED|LUNCH|BREAK|HOLIDAY|^[\\W_]*$", Pattern.CASE_INSENSITIVE);
    private static final long LOCK = 71_000_001L;
    private static final int CHUNK = 1_000;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public PosImportService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // =============================================================================================== public API
    /** Reads and checks the file and stores it for confirmation. Writes nothing to the history tables. */
    @Transactional
    public Preview preview(String rawName, byte[] data, String user) {
        String name = cleanName(rawName);
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) throw new BusinessRuleException("Only Excel files (.xlsx or .xls) can be imported.");
        if (data.length == 0) throw new BusinessRuleException("This file is empty.");
        String sha = sha256(data);
        expireOldJobs();

        Plan plan;
        try {
            plan = analyse(name, data);
        } catch (BusinessRuleException e) {
            return invalid(name, data.length, e.getMessage());
        }
        if (isImported(sha)) {
            return finish(null, plan, name, data.length, "ALREADY_IMPORTED", "This exact file was already imported. Nothing will be added again.");
        }
        String status = plan.newRecords == 0 ? "NOTHING_NEW" : "READY";
        String message = plan.newRecords == 0 ? "Every record in this file is already in the database, so there is nothing to import."
                : "Ready to import " + plan.rowsToImport + " rows. Nothing has been written yet.";
        UUID id = UUID.randomUUID();
        Preview p = finish(id.toString(), plan, name, data.length, status, message);
        try {
            jdbc.update("INSERT INTO pos_import_job (id, source, file_name, file_sha256, file_size, status, preview, file_data, uploaded_by) VALUES (?,?,?,?,?,'PREVIEWED',?,?,?)",
                    id, plan.source, name, sha, (long) data.length, json.writeValueAsString(p), "READY".equals(status) ? data : null, user);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    /** Imports a previewed file in one transaction; every count is checked against the database before it commits. */
    @Transactional
    public Result confirm(UUID jobId, String user) {
        jdbc.queryForList("SELECT 1 FROM (SELECT pg_advisory_xact_lock(?)) x", LOCK);   // one import at a time
        record Job(String source, String name, String sha, String status, byte[] data) { }
        Job job = jdbc.query("SELECT source, file_name, file_sha256, status, file_data FROM pos_import_job WHERE id = ? FOR UPDATE",
                rs -> rs.next() ? new Job(rs.getString(1), rs.getString(2), rs.getString(3).trim(), rs.getString(4), rs.getBytes(5)) : null, jobId);
        if (job == null) throw new NotFoundException("This upload was not found. Upload the file again.");
        if (!"PREVIEWED".equals(job.status())) throw new BusinessRuleException("This upload was already " + job.status().toLowerCase(Locale.ROOT) + ".");
        byte[] data = job.data() == null ? new byte[0] : job.data();
        String name = job.name(), sha = job.sha();
        if (data.length == 0) throw new BusinessRuleException("The uploaded file is no longer stored. Upload it again.");
        if (isImported(sha)) throw new BusinessRuleException("This exact file was already imported.");
        try {
            Plan plan = analyse(name, data);
            if (plan.newRecords == 0) throw new BusinessRuleException("Every record in this file is already in the database.");
            long skipped = plan.rowsRead - plan.rowsToImport;
            Long batch = jdbc.queryForObject("INSERT INTO pos_import_batch (source, file_name, file_sha256, rows_read, rows_loaded, rows_skipped, notes, status, rows_duplicate, rows_failed, imported_by, via) "
                            + "VALUES (?,?,?,?,?,?,?, 'IMPORTED', ?,?,?, 'UPLOAD') RETURNING id", Long.class,
                    plan.source, name, sha, (int) plan.rowsRead, (int) plan.rowsToImport, (int) skipped, plan.notesText(), (int) plan.duplicateRows, (int) plan.failed, user);
            plan.apply(batch);
            jdbc.update("UPDATE pos_import_job SET status = 'IMPORTED', file_data = NULL, finished_at = now(), batch_id = ? WHERE id = ?", batch, jobId);
            log.info("Excel import {} committed: {} rows read, {} loaded, {} duplicate, {} failed", plan.source, plan.rowsRead, plan.rowsToImport, plan.duplicateRows, plan.failed);
            return new Result(batch, plan.source, name, plan.rowsRead, plan.rowsToImport, plan.duplicateRows, plan.failed, "IMPORTED");
        } catch (RuntimeException e) {
            // The transaction rolls back (nothing is written). Record why in a separate, committed step so it shows in the history.
            log.warn("Excel import {} failed and was rolled back: {}", job.source(), e.getClass().getSimpleName());
            throw e;
        }
    }

    @Transactional
    public void cancel(UUID jobId) {
        int n = jdbc.update("UPDATE pos_import_job SET status = 'CANCELLED', file_data = NULL, finished_at = now() WHERE id = ? AND status = 'PREVIEWED'", jobId);
        if (n == 0) throw new NotFoundException("This upload was not found or is already finished.");
    }

    /** Marks a failed confirmation (called after the import transaction rolled back). */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void markFailed(UUID jobId, String message) {
        jdbc.update("UPDATE pos_import_job SET status = 'FAILED', file_data = NULL, finished_at = now(), error = ? WHERE id = ? AND status = 'PREVIEWED'",
                message == null ? "Import failed and was rolled back." : message.substring(0, Math.min(500, message.length())), jobId);
    }

    private void expireOldJobs() {
        jdbc.update("UPDATE pos_import_job SET status = 'CANCELLED', file_data = NULL, finished_at = now(), error = 'Expired: not confirmed within 24 hours' "
                + "WHERE status = 'PREVIEWED' AND created_at < now() - interval '24 hours'");
    }

    private boolean isImported(String sha) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM pos_import_batch WHERE file_sha256 = ?", Integer.class, sha);
        return n != null && n > 0;
    }

    // =============================================================================================== plan model
    /** A parsed file plus what it would add; {@link #apply} writes it and checks the result. */
    abstract static class Plan {
        String source;
        long rowsRead, failed, records, newRecords, rowsToImport, duplicateRows;
        LocalDate from, to;
        final Map<String, Long> notes = new TreeMap<>();
        List<String> sampleColumns = List.of();
        final List<List<String>> sample = new ArrayList<>();

        void note(String message) { notes.merge(message, 1L, Long::sum); }
        void fail(String message) { failed++; note(message); }
        String notesText() {
            String s = notes.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; "));
            return s.isEmpty() ? null : s.substring(0, Math.min(2000, s.length()));
        }
        void span(LocalDate d) {
            if (d == null) return;
            if (from == null || d.isBefore(from)) from = d;
            if (to == null || d.isAfter(to)) to = d;
        }
        abstract void apply(long batchId);
    }

    private Preview finish(String jobId, Plan p, String name, long size, String status, String message) {
        List<Issue> issues = p.notes.entrySet().stream().map(e -> new Issue(e.getKey(), e.getValue())).toList();
        return new Preview(jobId, name, size, p.source, label(p.source), status, message, p.rowsRead, p.records, p.newRecords, p.rowsToImport,
                p.duplicateRows, p.failed, p.from == null ? null : p.from.toString(), p.to == null ? null : p.to.toString(), issues, p.sampleColumns, p.sample);
    }

    private Preview invalid(String name, long size, String message) {
        return new Preview(null, name, size, null, "Unrecognised file", "INVALID", message, 0, 0, 0, 0, 0, 0, null, null, List.of(), List.of(), List.of());
    }

    static String label(String source) {
        return switch (source) {
            case "APPOINTMENTS" -> "Appointment data";
            case "CALL_LOG" -> "Call log";
            case "SERVICES_BY_STYLIST" -> "Services by stylist";
            case "SERVICES_BY_HOUR" -> "Services by hour";
            case "SERVICES_BY_CUSTOMER" -> "Services by customer";
            default -> "Services report";
        };
    }

    // =============================================================================================== file recognition
    /** Recognises the file by its columns (never by name alone) and builds the plan. */
    private Plan analyse(String fileName, byte[] data) {
        Plan[] holder = new Plan[1];
        ExcelSheet.read(data, header -> {
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.size(); i++) col.putIfAbsent(norm(header.get(i)), i);
            if (col.containsKey("appointmentid") && col.containsKey("customername") && col.containsKey("employeename")) {
                Appointments a = new Appointments(require(col, "appointmentid", "customername", "phone", "employeename", "status", "date", "time", "services"));
                holder[0] = a;
                return a::row;
            }
            if (col.containsKey("thedate") && col.containsKey("fullname") && col.containsKey("totalvisits")) {
                Calls c = new Calls(require(col, "customerid", "line", "thedate", "phone", "fullname", "totalvisits", "lastvisit", "firstname", "lastname"));
                holder[0] = c;
                return c::row;
            }
            if (col.containsKey("invoiceid") && col.containsKey("payamount") && col.containsKey("aptcreatedate")) {
                Lines l = new Lines(servicesSource(fileName),
                        require(col, "starttime", "endtime", "servicename", "stylistname", "customername", "cellphone", "iswalkin", "appointmentstatus",
                                "invoiceid", "paytype", "payamount", "tipamount", "paydate", "aptcreatedate"));
                holder[0] = l;
                return l::row;
            }
            throw new BusinessRuleException("These columns do not match any of the five salon exports (appointment data, call log, services by stylist / hour / customer).");
        });
        Plan plan = holder[0];
        if (plan == null) throw new BusinessRuleException("The file has a header but no data rows.");
        if (plan instanceof Appointments a) a.finish();
        else if (plan instanceof Calls c) c.finish();
        else if (plan instanceof Lines l) l.finish();
        if (plan.rowsRead == 0) throw new BusinessRuleException("The file has a header but no data rows.");
        return plan;
    }

    private static String servicesSource(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        if (n.contains("bystylist")) return "SERVICES_BY_STYLIST";
        if (n.contains("byhour")) return "SERVICES_BY_HOUR";
        if (n.contains("bycustomer")) return "SERVICES_BY_CUSTOMER";
        return "SERVICES_REPORT";
    }

    private static String norm(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    private static Map<String, Integer> require(Map<String, Integer> col, String... names) {
        List<String> missing = Arrays.stream(names).filter(n -> !col.containsKey(n)).toList();
        if (!missing.isEmpty()) throw new BusinessRuleException("The file is missing these columns: " + String.join(", ", missing) + ".");
        return col;
    }

    // =============================================================================================== cell helpers
    private static String clean(String v) {
        if (v == null) return null;
        String s = v.replaceAll("\\s+", " ").trim();
        return s.isEmpty() || s.equalsIgnoreCase("NULL") || s.equals("NaT") ? null : s;
    }

    /** Digits only. strict: a valid 10-digit US number or null (customer identity). Otherwise any 7-15 digit value (caller ID). */
    private static String phone(String v, boolean strict) {
        String s = clean(v);
        if (s == null) return null;
        String d = s.replaceAll("\\D", "");
        if (strict) {
            if (d.length() == 11 && d.startsWith("1")) d = d.substring(1);
            return d.length() == 10 ? d : null;
        }
        return d.length() >= 7 && d.length() <= 15 ? d : null;
    }

    private static String mask(String p) { return p == null || p.length() < 4 ? "-" : "***-***-" + p.substring(p.length() - 4); }

    private static BigDecimal money(String v) {
        String s = clean(v);
        if (s == null) return null;
        try {
            BigDecimal d = new BigDecimal(s);
            return d.signum() < 0 ? null : d.setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String stylist(String raw) {
        String n = raw.replaceAll("\\s+", " ").trim();
        return ALIASES.getOrDefault(n, n);
    }

    private static Long toLong(String v) {
        String s = clean(v);
        if (s == null) return null;
        try { return new BigDecimal(s).longValueExact(); } catch (RuntimeException e) { return null; }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String cleanName(String raw) {
        String n = raw == null ? "file" : raw.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        return n.isEmpty() ? "file" : n.substring(0, Math.min(255, n.length()));
    }

    private Map<String, Long> ensureStylists(Collection<String> names) {
        for (String n : new TreeSet<>(names)) jdbc.update("INSERT INTO pos_stylist (name) VALUES (?) ON CONFLICT (name) DO NOTHING", n);
        Map<String, Long> ids = new HashMap<>();
        jdbc.query("SELECT name, id FROM pos_stylist", rs -> { ids.put(rs.getString(1), rs.getLong(2)); });
        ALIASES.forEach((raw, canon) -> {
            if (ids.containsKey(canon)) jdbc.update("INSERT INTO pos_stylist_alias (raw_name, stylist_id) VALUES (?,?) ON CONFLICT DO NOTHING", raw, ids.get(canon));
        });
        return ids;
    }

    private static void expect(String what, long expected, long actual) {
        if (expected != actual) throw new IllegalStateException("Reconciliation failed for " + what + ": expected " + expected + ", found " + actual);
    }

    // =============================================================================================== appointment export
    private final class Appointments extends Plan {
        record Appt(String key, LocalDate date, LocalTime start, String status, Set<LocalTime> slots, Set<String> stylists, Set<String> services, int[] rows) { }

        private final int cId, cName, cPhone, cEmp, cStatus, cDate, cTime, cSvc;
        final Map<Long, Appt> appts = new LinkedHashMap<>();
        final Map<String, Map<String, Integer>> nameVotes = new HashMap<>();
        Set<Long> fresh = new HashSet<>();

        Appointments(Map<String, Integer> col) {
            source = "APPOINTMENTS";
            cId = col.get("appointmentid"); cName = col.get("customername"); cPhone = col.get("phone"); cEmp = col.get("employeename");
            cStatus = col.get("status"); cDate = col.get("date"); cTime = col.get("time"); cSvc = col.get("services");
        }

        void row(ExcelSheet.Row r) {
            rowsRead++;
            Long id = toLong(r.get(cId));
            LocalDate date = ExcelSheet.parseDate(clean(r.get(cDate)));
            LocalTime slot = ExcelSheet.parseTime(clean(r.get(cTime)));
            String status = clean(r.get(cStatus)), name = clean(r.get(cName)), emp = clean(r.get(cEmp)), svc = clean(r.get(cSvc));
            if (id == null || date == null || slot == null) { fail("row rejected: bad appointment id, date or time"); return; }
            if (status == null || !STATUSES.contains(status) || name == null || emp == null || svc == null) { fail("row rejected: missing or invalid status, customer, stylist or service"); return; }
            String ph = phone(r.get(cPhone), true);
            if (clean(r.get(cPhone)) == null) note("rows without a phone number (customer identified by name only)");
            else if (ph == null) note("rows with an invalid phone number (treated as no phone)");
            String key = ph != null ? "P:" + ph : "N:" + name.toUpperCase(Locale.ROOT);
            nameVotes.computeIfAbsent(key, k -> new HashMap<>()).merge(name, 1, Integer::sum);
            Appt a = appts.get(id);
            if (a == null) {
                a = new Appt(key, date, slot, status, new TreeSet<>(), new TreeSet<>(), new TreeSet<>(), new int[]{0});
                appts.put(id, a);
            } else if (!a.key.equals(key) || !a.date.equals(date) || !a.status.equals(status)) {
                note("appointment rows that disagree (the first one is kept)");
            }
            a.rows[0]++;
            a.slots.add(slot);
            for (String s : emp.split(",")) if (!s.isBlank()) a.stylists.add(stylist(s));
            for (String s : svc.split(", ")) if (!s.isBlank()) a.services.add(s.trim());
        }

        void finish() {
            records = appts.size();
            Set<Long> existing = new HashSet<>(jdbc.queryForList("SELECT id FROM pos_appointment", Long.class));
            long dupRows = 0, newRows = 0;
            for (Map.Entry<Long, Appt> e : appts.entrySet()) {
                if (existing.contains(e.getKey())) { dupRows += e.getValue().rows[0]; continue; }
                fresh.add(e.getKey());
                newRows += e.getValue().rows[0];
                span(e.getValue().date);
            }
            newRecords = fresh.size();
            duplicateRows = dupRows;
            rowsToImport = newRows;
            if (dupRows > 0) notes.put("rows of appointments that already exist (left unchanged)", dupRows);
            sampleColumns = List.of("Appointment", "Customer", "Phone", "Stylist", "Status", "Date", "Time", "Services");
            for (Long id : fresh) {
                if (sample.size() >= 8) break;
                Appt a = appts.get(id);
                String ph = a.key.startsWith("P:") ? a.key.substring(2) : null;
                sample.add(List.of(String.valueOf(id), topName(a.key), mask(ph), String.join(", ", a.stylists), a.status, a.date.toString(), a.start.toString(), String.join(", ", a.services)));
            }
        }

        String topName(String key) {
            return nameVotes.get(key).entrySet().stream().max(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey())).get().getKey();
        }

        @Override
        void apply(long batch) {
            Map<String, Long> stylistIds = ensureStylists(fresh.stream().flatMap(i -> appts.get(i).stylists.stream()).collect(Collectors.toSet()));
            Set<String> keys = fresh.stream().map(i -> appts.get(i).key).collect(Collectors.toCollection(TreeSet::new));
            List<String> keyList = new ArrayList<>(keys);
            for (int i = 0; i < keyList.size(); i += CHUNK) {
                jdbc.batchUpdate("INSERT INTO pos_customer (customer_key, full_name, phone) VALUES (?,?,?) ON CONFLICT (customer_key) DO NOTHING",
                        keyList.subList(i, Math.min(keyList.size(), i + CHUNK)), CHUNK, (ps, k) -> {
                            ps.setString(1, k); ps.setString(2, topName(k)); ps.setString(3, k.startsWith("P:") ? k.substring(2) : null);
                        });
            }
            Map<String, Long> custIds = new HashMap<>();
            jdbc.query("SELECT customer_key, id FROM pos_customer", rs -> { custIds.put(rs.getString(1), rs.getLong(2)); });
            List<Long> ids = new ArrayList<>(fresh);
            Collections.sort(ids);
            for (int i = 0; i < ids.size(); i += CHUNK) {
                List<Long> part = ids.subList(i, Math.min(ids.size(), i + CHUNK));
                jdbc.batchUpdate("INSERT INTO pos_appointment (id, customer_id, appt_date, start_time, slot_count, status, batch_id) VALUES (?,?,?,?,?,?,?) ON CONFLICT (id) DO NOTHING",
                        part, CHUNK, (ps, id) -> {
                            Appt a = appts.get(id);
                            ps.setLong(1, id); ps.setLong(2, custIds.get(a.key)); ps.setObject(3, a.date); ps.setObject(4, a.start);
                            ps.setInt(5, a.slots.size()); ps.setString(6, a.status); ps.setLong(7, batch);
                        });
            }
            List<Object[]> links = new ArrayList<>(), svcs = new ArrayList<>(), slots = new ArrayList<>();
            for (Long id : ids) {
                Appt a = appts.get(id);
                for (String s : a.stylists) links.add(new Object[]{id, stylistIds.get(s)});
                for (String s : a.services) svcs.add(new Object[]{id, s});
                for (LocalTime t : a.slots) slots.add(new Object[]{id, t});
            }
            batch("INSERT INTO pos_appointment_stylist VALUES (?,?) ON CONFLICT DO NOTHING", links);
            batch("INSERT INTO pos_appointment_service VALUES (?,?) ON CONFLICT DO NOTHING", svcs);
            batch("INSERT INTO pos_appointment_slot VALUES (?,?) ON CONFLICT DO NOTHING", slots);

            // reconcile against the database
            expect("appointments", newRecords, jdbc.queryForObject("SELECT count(*) FROM pos_appointment WHERE batch_id = ?", Long.class, batch));
            expect("appointment-stylist links", links.size(), jdbc.queryForObject("SELECT count(*) FROM pos_appointment_stylist s JOIN pos_appointment a ON a.id = s.appointment_id WHERE a.batch_id = ?", Long.class, batch));
            expect("appointment-service links", svcs.size(), jdbc.queryForObject("SELECT count(*) FROM pos_appointment_service s JOIN pos_appointment a ON a.id = s.appointment_id WHERE a.batch_id = ?", Long.class, batch));
            expect("time slots", slots.size(), jdbc.queryForObject("SELECT count(*) FROM pos_appointment_slot s JOIN pos_appointment a ON a.id = s.appointment_id WHERE a.batch_id = ?", Long.class, batch));
        }
    }

    private void batch(String sql, List<Object[]> rows) {
        for (int i = 0; i < rows.size(); i += CHUNK) jdbc.batchUpdate(sql, rows.subList(i, Math.min(rows.size(), i + CHUNK)));
    }

    // =============================================================================================== call log
    private final class Calls extends Plan {
        record Call(LocalDateTime at, String line, String phone, String label, String name, Integer ref, Integer visits, LocalDateTime last, String first, String lastName) { }

        private final int cRef, cLine, cDate, cPhone, cName, cVisits, cLast, cFirst, cLastName;
        final Map<String, Call> calls = new LinkedHashMap<>();
        List<Call> fresh = new ArrayList<>();

        Calls(Map<String, Integer> col) {
            source = "CALL_LOG";
            cRef = col.get("customerid"); cLine = col.get("line"); cDate = col.get("thedate"); cPhone = col.get("phone"); cName = col.get("fullname");
            cVisits = col.get("totalvisits"); cLast = col.get("lastvisit"); cFirst = col.get("firstname"); cLastName = col.get("lastname");
        }

        private String key(LocalDateTime at, String who, String line) { return at.truncatedTo(ChronoUnit.MILLIS) + "|" + who + "|" + line; }

        void row(ExcelSheet.Row r) {
            rowsRead++;
            LocalDateTime at = ExcelSheet.parseDateTime(clean(r.get(cDate)));
            if (at == null) { fail("row rejected: bad call date"); return; }
            String ph = phone(r.get(cPhone), false), label = null;
            if (ph == null) { label = Optional.ofNullable(clean(r.get(cPhone))).orElse("UNKNOWN").toUpperCase(Locale.ROOT); label = label.substring(0, Math.min(30, label.length())); note("calls without a usable number (PRIVATE, OUT-OF-AREA, ...) kept with a label"); }
            String line = Optional.ofNullable(clean(r.get(cLine))).orElse("1");
            if (!line.matches("\\d{1,5}")) { line = "1"; note("non-numeric line number set to 1"); }
            String name = clean(r.get(cName));
            if (name != null) {
                name = name.replaceFirst("^\\[V\\]", "").trim();
                if (name.isEmpty() || name.toLowerCase(Locale.ROOT).startsWith("not availabl")) name = null;
            }
            Long ref = toLong(r.get(cRef)), visits = toLong(r.get(cVisits));
            String k = key(at, ph != null ? ph : label, line);
            if (calls.containsKey(k)) { duplicateRows++; note("repeated call (same time, number and line) inside the file"); return; }
            calls.put(k, new Call(at, line, ph, label, name, ref == null ? null : ref.intValue(), visits == null ? null : visits.intValue(),
                    ExcelSheet.parseDateTime(clean(r.get(cLast))), clean(r.get(cFirst)), clean(r.get(cLastName))));
        }

        void finish() {
            records = calls.size();
            if (calls.isEmpty()) return;
            LocalDateTime lo = calls.values().stream().map(Call::at).min(Comparator.naturalOrder()).get();
            LocalDateTime hi = calls.values().stream().map(Call::at).max(Comparator.naturalOrder()).get();
            Set<String> existing = new HashSet<>();
            jdbc.query("SELECT called_at, coalesce(phone, phone_label), line FROM pos_call_log WHERE called_at BETWEEN ? AND ?", rs -> {
                existing.add(key(rs.getTimestamp(1).toLocalDateTime(), rs.getString(2), rs.getString(3)));
            }, Timestamp.valueOf(lo.minusSeconds(1)), Timestamp.valueOf(hi.plusSeconds(1)));
            long already = 0;
            for (Map.Entry<String, Call> e : calls.entrySet()) {
                if (existing.contains(e.getKey())) { already++; continue; }
                fresh.add(e.getValue());
                span(e.getValue().at.toLocalDate());
            }
            if (already > 0) { duplicateRows += already; notes.put("calls that are already in the database (left unchanged)", already); }
            newRecords = fresh.size();
            rowsToImport = newRecords;
            sampleColumns = List.of("Called at", "Line", "Phone", "Caller", "Total visits");
            for (Call c : fresh) {
                if (sample.size() >= 8) break;
                sample.add(List.of(c.at.toString(), c.line, c.phone != null ? mask(c.phone) : c.label, c.name == null ? "-" : c.name, c.visits == null ? "-" : String.valueOf(c.visits)));
            }
        }

        @Override
        void apply(long batch) {
            for (int i = 0; i < fresh.size(); i += CHUNK) {
                jdbc.batchUpdate("INSERT INTO pos_call_log (called_at, line, phone, phone_label, caller_name, pos_customer_ref, total_visits, last_visit, first_name, last_name, batch_id) "
                                + "VALUES (?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING",
                        fresh.subList(i, Math.min(fresh.size(), i + CHUNK)), CHUNK, (ps, c) -> {
                            ps.setObject(1, c.at); ps.setString(2, c.line); ps.setString(3, c.phone); ps.setString(4, c.label); ps.setString(5, c.name);
                            ps.setObject(6, c.ref); ps.setObject(7, c.visits); ps.setObject(8, c.last); ps.setString(9, c.first); ps.setString(10, c.lastName); ps.setLong(11, batch);
                        });
            }
            expect("call records", newRecords, jdbc.queryForObject("SELECT count(*) FROM pos_call_log WHERE batch_id = ?", Long.class, batch));
        }
    }

    // =============================================================================================== services-for-date reports
    private final class Lines extends Plan {
        record Line(String key, LocalTime start, LocalTime end, String service, String stylist, String customer, String phone, boolean walkin, boolean blocked,
                    String status, String invoice, String payType, BigDecimal amount, BigDecimal tip, LocalDateTime paidAt, LocalDateTime created) { }

        private final int[] c;
        final Map<String, Line> lines = new LinkedHashMap<>();
        List<Line> fresh = new ArrayList<>();

        Lines(String src, Map<String, Integer> col) {
            source = src;
            String[] names = {"starttime", "endtime", "servicename", "stylistname", "customername", "cellphone", "iswalkin", "appointmentstatus",
                    "invoiceid", "paytype", "payamount", "tipamount", "paydate", "aptcreatedate"};
            c = Arrays.stream(names).mapToInt(col::get).toArray();
        }

        private static String t(LocalTime x) { return x == null ? "" : String.valueOf(x.toSecondOfDay()); }
        private static String d(LocalDateTime x) { return x == null ? "" : x.truncatedTo(ChronoUnit.MILLIS).toString(); }
        private static String key(LocalTime s, LocalTime e, String svc, String sty, String cust, String inv, LocalDateTime created, LocalDateTime paid) {
            return String.join("|", t(s), t(e), svc.toLowerCase(Locale.ROOT), sty == null ? "" : sty.toLowerCase(Locale.ROOT), cust == null ? "" : cust.toLowerCase(Locale.ROOT), inv == null ? "" : inv, d(created), d(paid));
        }

        void row(ExcelSheet.Row r) {
            rowsRead++;
            String svc = clean(r.get(c[2])), status = clean(r.get(c[7]));
            if (svc == null || status == null || !STATUSES.contains(status)) { fail("row rejected: missing service or invalid status"); return; }
            LocalTime start = ExcelSheet.parseTime(clean(r.get(c[0]))), end = ExcelSheet.parseTime(clean(r.get(c[1])));
            String sty = clean(r.get(c[3])), cust = clean(r.get(c[4]));
            sty = sty == null ? null : stylist(sty);
            String inv = Optional.ofNullable(clean(r.get(c[8]))).map(v -> v.matches("\\d+\\.0+") ? v.substring(0, v.indexOf('.')) : v).orElse(null);
            LocalDateTime paid = ExcelSheet.parseDateTime(clean(r.get(c[12]))), created = ExcelSheet.parseDateTime(clean(r.get(c[13])));
            BigDecimal amount = money(r.get(c[10])), tip = money(r.get(c[11]));
            if (clean(r.get(c[10])) != null && amount == null) note("pay amounts that were not a valid number were left empty");
            boolean blocked = cust != null && BLOCKED.matcher(cust).find();
            if (blocked) note("lunch / closed-day placeholder rows (flagged, never counted as customers or sales)");
            String k = key(start, end, svc, sty, cust, inv, created, paid);
            if (lines.containsKey(k)) { duplicateRows++; note("identical rows repeated inside the file (loaded once)"); return; }
            lines.put(k, new Line(k, start, end, svc, sty, cust, phone(r.get(c[5]), true), "1".equals(clean(r.get(c[6]))), blocked, status, inv,
                    clean(r.get(c[9])), amount, tip, paid, created));
        }

        void finish() {
            records = lines.size();
            Set<String> existing = new HashSet<>();
            jdbc.query("SELECT l.start_time, l.end_time, l.service_name, st.name, l.customer_name, l.invoice_id, l.created_at_pos, l.paid_at "
                    + "FROM pos_service_line l LEFT JOIN pos_stylist st ON st.id = l.stylist_id", rs -> {
                java.sql.Time s = rs.getTime(1), e = rs.getTime(2);
                Timestamp cr = rs.getTimestamp(7), pd = rs.getTimestamp(8);
                existing.add(key(s == null ? null : s.toLocalTime(), e == null ? null : e.toLocalTime(), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), cr == null ? null : cr.toLocalDateTime(), pd == null ? null : pd.toLocalDateTime()));
            });
            long already = 0;
            for (Line l : lines.values()) {
                if (existing.contains(l.key)) { already++; continue; }
                fresh.add(l);
                span(l.paidAt != null ? l.paidAt.toLocalDate() : l.created != null ? l.created.toLocalDate() : null);
            }
            if (already > 0) { duplicateRows += already; notes.put("rows already in the database (e.g. loaded from another report; left unchanged)", already); }
            newRecords = fresh.size();
            rowsToImport = newRecords;
            sampleColumns = List.of("Start", "End", "Service", "Stylist", "Customer", "Phone", "Status", "Invoice", "Pay type", "Amount");
            for (Line l : fresh) {
                if (sample.size() >= 8) break;
                sample.add(List.of(l.start == null ? "-" : l.start.toString(), l.end == null ? "-" : l.end.toString(), l.service, l.stylist == null ? "-" : l.stylist,
                        l.customer == null ? "-" : l.customer, mask(l.phone), l.status, l.invoice == null ? "-" : l.invoice, l.payType == null ? "-" : l.payType,
                        l.amount == null ? "-" : l.amount.toPlainString()));
            }
            long noDate = fresh.stream().filter(l -> l.amount != null && l.paidAt == null).count();
            if (noDate > 0) notes.put("rows with an amount but no payment date (kept, but not counted as revenue)", noDate);
        }

        @Override
        void apply(long batch) {
            Map<String, Long> ids = ensureStylists(fresh.stream().map(Line::stylist).filter(Objects::nonNull).collect(Collectors.toSet()));
            for (int i = 0; i < fresh.size(); i += CHUNK) {
                jdbc.batchUpdate("INSERT INTO pos_service_line (natural_key, source, start_time, end_time, service_name, stylist_id, customer_name, phone, is_walkin, is_blocked, status, "
                                + "invoice_id, pay_type, pay_amount, tip_amount, paid_at, created_at_pos, batch_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT (natural_key) DO NOTHING",
                        fresh.subList(i, Math.min(fresh.size(), i + CHUNK)), CHUNK, (ps, l) -> {
                            ps.setString(1, sha256(l.key.getBytes(StandardCharsets.UTF_8))); ps.setString(2, source); ps.setObject(3, l.start); ps.setObject(4, l.end);
                            ps.setString(5, l.service); ps.setObject(6, l.stylist == null ? null : ids.get(l.stylist)); ps.setString(7, l.customer); ps.setString(8, l.phone);
                            ps.setBoolean(9, l.walkin); ps.setBoolean(10, l.blocked); ps.setString(11, l.status); ps.setString(12, l.invoice); ps.setString(13, l.payType);
                            ps.setBigDecimal(14, l.amount); ps.setBigDecimal(15, l.tip); ps.setObject(16, l.paidAt); ps.setObject(17, l.created); ps.setLong(18, batch);
                        });
            }
            expect("service lines", newRecords, jdbc.queryForObject("SELECT count(*) FROM pos_service_line WHERE batch_id = ?", Long.class, batch));
            BigDecimal expected = fresh.stream().map(l -> l.amount == null ? BigDecimal.ZERO : l.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal actual = jdbc.queryForObject("SELECT coalesce(sum(pay_amount), 0) FROM pos_service_line WHERE batch_id = ?", BigDecimal.class, batch);
            if (expected.compareTo(actual) != 0) throw new IllegalStateException("Reconciliation failed for the sum of pay amounts");
        }
    }
}
