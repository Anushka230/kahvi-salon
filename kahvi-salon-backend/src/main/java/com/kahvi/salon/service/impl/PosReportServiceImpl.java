package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.dto.PosDtos.*;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.service.PosReportService;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class PosReportServiceImpl implements PosReportService {

    private static final Set<String> STATUSES = Set.of("Close", "Open", "Progress", "Cancel");
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_DAILY_DAYS = 366;

    /** Number of services per appointment, computed once per query instead of per row. */
    private static final String SERVICE_COUNT_JOIN =
            " LEFT JOIN (SELECT appointment_id, count(*) AS n FROM pos_appointment_service GROUP BY appointment_id) sc ON sc.appointment_id = a.id ";
    private static final String SERVICES_PERFORMED = "COALESCE(SUM(CASE WHEN a.status = 'Close' THEN sc.n ELSE 0 END), 0)";
    private static final String COMPLETED = "COUNT(DISTINCT a.id) FILTER (WHERE a.status = 'Close')";
    private static final String CANCELLED = "COUNT(DISTINCT a.id) FILTER (WHERE a.status = 'Cancel')";

    private final NamedParameterJdbcTemplate jdbc;

    public PosReportServiceImpl(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------------------------------ helpers
    private record Where(String sql, MapSqlParameterSource params) { }

    /** Builds the WHERE clause for queries over pos_appointment a. All values are bound parameters. */
    private Where appointmentWhere(Filter f, boolean withStylist) {
        validate(f);
        List<String> c = new ArrayList<>();
        MapSqlParameterSource p = new MapSqlParameterSource();
        if (f.from() != null) { c.add("a.appt_date >= :from"); p.addValue("from", f.from()); }
        if (f.to() != null) { c.add("a.appt_date <= :to"); p.addValue("to", f.to()); }
        if (f.customerId() != null) { c.add("a.customer_id = :customerId"); p.addValue("customerId", f.customerId()); }
        if (f.status() != null) { c.add("a.status = :status"); p.addValue("status", f.status()); }
        if (withStylist && f.stylistId() != null) {
            c.add("EXISTS (SELECT 1 FROM pos_appointment_stylist fs WHERE fs.appointment_id = a.id AND fs.stylist_id = :stylistId)");
            p.addValue("stylistId", f.stylistId());
        }
        return new Where(c.isEmpty() ? "" : " WHERE " + String.join(" AND ", c), p);
    }

    private void validate(Filter f) {
        if (f.from() != null && f.to() != null && f.from().isAfter(f.to())) {
            throw new BusinessRuleException("The start date must not be after the end date.");
        }
        if (f.status() != null && !STATUSES.contains(f.status())) {
            throw new BusinessRuleException("Unknown status. Use one of: Close, Open, Progress, Cancel.");
        }
    }

    private static String mask(String phone, String label) {
        if (phone == null) return label == null ? "—" : label;
        return phone.length() >= 4 ? "***-***-" + phone.substring(phone.length() - 4) : "***";
    }

    private static String like(String q) {
        String escaped = q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped.toLowerCase() + "%";
    }

    /** LIKE pattern for the digits typed in a search box; '-' never matches a (digits-only) phone when none were typed. */
    private static String phonePattern(String q) {
        String digits = q.replaceAll("\\D", "");
        return digits.isEmpty() ? "-" : "%" + digits + "%";
    }

    private static LocalDate date(ResultSet rs, String col) throws SQLException {
        java.sql.Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }

    private static LocalDateTime ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toLocalDateTime();
    }

    private static LocalTime time(ResultSet rs, String col) throws SQLException {
        java.sql.Time t = rs.getTime(col);
        return t == null ? null : t.toLocalTime();
    }

    private <T> PageResponse<T> page(String select, String from, MapSqlParameterSource p, String orderBy, int page, int size, RowMapper<T> mapper) {
        int s = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int pg = Math.max(0, page);
        Long total = jdbc.queryForObject("SELECT count(*) FROM (" + "SELECT 1 " + from + ") t", p, Long.class);
        p.addValue("limit", s).addValue("offset", (long) pg * s);
        List<T> rows = jdbc.query(select + " " + from + " ORDER BY " + orderBy + " LIMIT :limit OFFSET :offset", p, mapper);
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, pg, s, t, (int) Math.ceil(t / (double) s));
    }

    // -------------------------------------------------------------------------------------------- meta
    @Override
    public List<ImportBatch> imports() {
        // Committed imports, plus uploads whose confirmation failed and was rolled back (they wrote nothing).
        return jdbc.query("SELECT id::text AS id, source, file_name, rows_read, rows_loaded, rows_skipped, rows_duplicate, rows_failed, status, via, imported_by, notes, imported_at FROM pos_import_batch "
                        + "UNION ALL SELECT 'job-' || id::text, source, file_name, 0, 0, 0, 0, 0, status, 'UPLOAD', uploaded_by, error, created_at FROM pos_import_job WHERE status = 'FAILED' "
                        + "ORDER BY imported_at DESC, id DESC",
                new MapSqlParameterSource(), (rs, i) -> new ImportBatch(rs.getString("id"), rs.getString("source"), rs.getString("file_name"), rs.getInt("rows_read"),
                        rs.getInt("rows_loaded"), rs.getInt("rows_skipped"), rs.getInt("rows_duplicate"), rs.getInt("rows_failed"), rs.getString("status"),
                        rs.getString("via"), rs.getString("imported_by"), rs.getString("notes"), rs.getObject("imported_at", java.time.OffsetDateTime.class)));
    }

    @Override
    public Meta meta() {
        MapSqlParameterSource none = new MapSqlParameterSource();
        List<Stylist> stylists = jdbc.query("SELECT id, name FROM pos_stylist ORDER BY name", none,
                (rs, i) -> new Stylist(rs.getLong("id"), rs.getString("name")));
        return jdbc.queryForObject("""
                SELECT (SELECT min(appt_date) FROM pos_appointment) AS a_min, (SELECT max(appt_date) FROM pos_appointment) AS a_max,
                       (SELECT min(called_at)::date FROM pos_call_log) AS c_min, (SELECT max(called_at)::date FROM pos_call_log) AS c_max,
                       (SELECT count(*) FROM pos_appointment) AS appts,
                       (SELECT count(DISTINCT customer_id) FROM pos_appointment) AS custs,
                       (SELECT count(*) FROM pos_call_log) AS calls,
                       (SELECT count(*) FROM pos_service_line) AS lines
                """, none, (rs, i) -> new Meta(date(rs, "a_min"), date(rs, "a_max"), date(rs, "c_min"), date(rs, "c_max"),
                rs.getLong("appts"), rs.getLong("custs"), rs.getLong("calls"), rs.getLong("lines"), stylists));
    }

    // ----------------------------------------------------------------------------------------- summary
    @Override
    public Summary summary(Filter f) {
        Where w = appointmentWhere(f, true);
        long[] a = jdbc.queryForObject("SELECT COUNT(DISTINCT a.id), COUNT(DISTINCT a.customer_id), " + SERVICES_PERFORMED + ", "
                        + COMPLETED + ", " + CANCELLED + ", COUNT(DISTINCT a.id) FILTER (WHERE a.status = 'Open'), "
                        + "COUNT(DISTINCT a.id) FILTER (WHERE a.status = 'Progress') FROM pos_appointment a" + SERVICE_COUNT_JOIN + w.sql(),
                w.params(), (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getLong(6), rs.getLong(7)});
        MapSqlParameterSource cp = new MapSqlParameterSource();
        StringBuilder cw = new StringBuilder();
        if (f.from() != null) { cw.append(cw.isEmpty() ? " WHERE" : " AND").append(" called_at >= :cfrom"); cp.addValue("cfrom", f.from().atStartOfDay()); }
        if (f.to() != null) { cw.append(cw.isEmpty() ? " WHERE" : " AND").append(" called_at < :cto"); cp.addValue("cto", f.to().plusDays(1).atStartOfDay()); }
        Long calls = jdbc.queryForObject("SELECT count(*) FROM pos_call_log" + cw, cp, Long.class);
        return new Summary(f.from(), f.to(), a[0], a[1], a[2], a[3], a[4], a[5], a[6], calls == null ? 0 : calls);
    }

    // ---------------------------------------------------------------------------------------- stylist
    @Override
    public List<StylistStat> byStylist(Filter f) {
        Where w = appointmentWhere(f, false);
        String stylistCond = f.stylistId() == null ? "" : (w.sql().isEmpty() ? " WHERE" : " AND") + " st.id = :stylistId";
        if (f.stylistId() != null) w.params().addValue("stylistId", f.stylistId());
        return jdbc.query("SELECT st.id, st.name, COUNT(DISTINCT a.id) AS appts, " + COMPLETED + " AS done, " + CANCELLED + " AS cancelled, "
                        + SERVICES_PERFORMED + " AS services, COUNT(DISTINCT a.customer_id) AS customers "
                        + "FROM pos_appointment a JOIN pos_appointment_stylist ps ON ps.appointment_id = a.id "
                        + "JOIN pos_stylist st ON st.id = ps.stylist_id" + SERVICE_COUNT_JOIN + w.sql() + stylistCond
                        + " GROUP BY st.id, st.name ORDER BY appts DESC, st.name", w.params(),
                (rs, i) -> new StylistStat(rs.getLong("id"), rs.getString("name"), rs.getLong("appts"), rs.getLong("done"),
                        rs.getLong("cancelled"), rs.getLong("services"), rs.getLong("customers")));
    }

    // ------------------------------------------------------------------------------------------ hour
    @Override
    public List<HourStat> byHour(Filter f) {
        Where w = appointmentWhere(f, true);
        return jdbc.query("SELECT EXTRACT(HOUR FROM a.start_time)::int AS hr, COUNT(DISTINCT a.id) AS appts, " + COMPLETED + " AS done, "
                        + CANCELLED + " AS cancelled, " + SERVICES_PERFORMED + " AS services FROM pos_appointment a" + SERVICE_COUNT_JOIN
                        + w.sql() + " GROUP BY hr ORDER BY hr", w.params(),
                (rs, i) -> new HourStat(rs.getInt("hr"), rs.getLong("appts"), rs.getLong("done"), rs.getLong("cancelled"), rs.getLong("services")));
    }

    // ------------------------------------------------------------------------------- daily / monthly
    @Override
    public List<PeriodStat> report(Filter f, String granularity) {
        boolean daily = "DAY".equalsIgnoreCase(granularity);
        if (!daily && !"MONTH".equalsIgnoreCase(granularity)) {
            throw new BusinessRuleException("granularity must be DAY or MONTH.");
        }
        if (daily && (f.from() == null || f.to() == null || ChronoUnit.DAYS.between(f.from(), f.to()) >= MAX_DAILY_DAYS)) {
            throw new BusinessRuleException("A daily report needs a from/to range of at most " + MAX_DAILY_DAYS + " days.");
        }
        Where w = appointmentWhere(f, true);
        String key = daily ? "to_char(a.appt_date, 'YYYY-MM-DD')" : "to_char(a.appt_date, 'YYYY-MM')";
        return jdbc.query("SELECT " + key + " AS period, COUNT(DISTINCT a.id) AS appts, " + COMPLETED + " AS done, " + CANCELLED + " AS cancelled, "
                        + "COUNT(DISTINCT a.customer_id) AS customers, " + SERVICES_PERFORMED + " AS services FROM pos_appointment a"
                        + SERVICE_COUNT_JOIN + w.sql() + " GROUP BY period ORDER BY period", w.params(),
                (rs, i) -> new PeriodStat(rs.getString("period"), rs.getLong("appts"), rs.getLong("done"), rs.getLong("cancelled"),
                        rs.getLong("customers"), rs.getLong("services")));
    }

    // --------------------------------------------------------------------------------------- customers
    @Override
    public PageResponse<CustomerRow> customers(Filter f, String q, int page, int size) {
        Where w = appointmentWhere(f, true);
        String where = w.sql();
        if (q != null && !q.isBlank()) {
            where += (where.isEmpty() ? " WHERE" : " AND") + " (lower(c.full_name) LIKE :q ESCAPE '\\' OR c.phone LIKE :qd)";
            w.params().addValue("q", like(q)).addValue("qd", phonePattern(q));
        }
        String from = "FROM pos_appointment a JOIN pos_customer c ON c.id = a.customer_id" + where + " GROUP BY c.id, c.full_name, c.phone";
        // count over the grouped rows
        Long total = jdbc.queryForObject("SELECT count(*) FROM (SELECT c.id " + from + ") t", w.params(), Long.class);
        int s = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int pg = Math.max(0, page);
        w.params().addValue("limit", s).addValue("offset", (long) pg * s);
        List<CustomerRow> rows = jdbc.query("SELECT c.id, c.full_name, c.phone, COUNT(DISTINCT a.id) AS visits, "
                + COMPLETED + " AS done, min(a.appt_date) AS first_visit, max(a.appt_date) AS last_visit " + from
                + " ORDER BY last_visit DESC, c.id LIMIT :limit OFFSET :offset", w.params(),
                (rs, i) -> new CustomerRow(rs.getLong("id"), rs.getString("full_name"), mask(rs.getString("phone"), null),
                        rs.getLong("visits"), rs.getLong("done"), date(rs, "first_visit"), date(rs, "last_visit")));
        long t = total == null ? 0 : total;
        return new PageResponse<>(rows, pg, s, t, (int) Math.ceil(t / (double) s));
    }

    @Override
    public CustomerDetail customer(long id) {
        List<CustomerDetail> found = jdbc.query("SELECT c.id, c.full_name, c.phone, "
                        + "(SELECT count(*) FROM pos_call_log cl WHERE c.phone IS NOT NULL AND cl.phone = c.phone) AS calls "
                        + "FROM pos_customer c WHERE c.id = :id", new MapSqlParameterSource("id", id),
                (rs, i) -> new CustomerDetail(rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"), rs.getLong("calls"), List.of()));
        if (found.isEmpty()) throw new NotFoundException("Customer not found.");
        CustomerDetail c = found.get(0);
        List<AppointmentRow> history = appointments(new Filter(null, null, null, id, null), null, 0, MAX_PAGE_SIZE).content();
        return new CustomerDetail(c.id(), c.name(), c.phone(), c.totalCalls(), history);
    }

    // ------------------------------------------------------------------------------------ appointments
    @Override
    public PageResponse<AppointmentRow> appointments(Filter f, String q, int page, int size) {
        Where w = appointmentWhere(f, true);
        String where = w.sql();
        if (q != null && !q.isBlank()) {
            where += (where.isEmpty() ? " WHERE" : " AND") + " (lower(c.full_name) LIKE :q ESCAPE '\\' OR c.phone LIKE :qd OR CAST(a.id AS text) = :qid)";
            w.params().addValue("q", like(q)).addValue("qd", phonePattern(q)).addValue("qid", q.trim());
        }
        String select = "SELECT a.id, a.appt_date, a.start_time, a.slot_count, a.status, c.id AS cid, c.full_name, c.phone, "
                + "(SELECT string_agg(st.name, ', ' ORDER BY st.name) FROM pos_appointment_stylist ps JOIN pos_stylist st ON st.id = ps.stylist_id WHERE ps.appointment_id = a.id) AS stylists, "
                + "(SELECT string_agg(sv.service_name, ', ' ORDER BY sv.service_name) FROM pos_appointment_service sv WHERE sv.appointment_id = a.id) AS services";
        return page(select, "FROM pos_appointment a JOIN pos_customer c ON c.id = a.customer_id" + where, w.params(),
                "a.appt_date DESC, a.start_time DESC, a.id DESC", page, size,
                (rs, i) -> new AppointmentRow(rs.getLong("id"), date(rs, "appt_date"), time(rs, "start_time"), rs.getInt("slot_count"),
                        rs.getString("status"), rs.getLong("cid"), rs.getString("full_name"), mask(rs.getString("phone"), null),
                        rs.getString("stylists"), rs.getString("services")));
    }

    // -------------------------------------------------------------------------------------------- calls
    private Where callWhere(LocalDate from, LocalDate to, String q) {
        if (from != null && to != null && from.isAfter(to)) throw new BusinessRuleException("The start date must not be after the end date.");
        List<String> c = new ArrayList<>();
        MapSqlParameterSource p = new MapSqlParameterSource();
        if (from != null) { c.add("cl.called_at >= :from"); p.addValue("from", from.atStartOfDay()); }
        if (to != null) { c.add("cl.called_at < :to"); p.addValue("to", to.plusDays(1).atStartOfDay()); }
        if (q != null && !q.isBlank()) {
            c.add("(lower(coalesce(cl.caller_name, '')) LIKE :q ESCAPE '\\' OR lower(coalesce(cl.first_name, '')) LIKE :q ESCAPE '\\' OR cl.phone LIKE :qd)");
            p.addValue("q", like(q)).addValue("qd", phonePattern(q));
        }
        return new Where(c.isEmpty() ? "" : " WHERE " + String.join(" AND ", c), p);
    }

    @Override
    public PageResponse<CallRow> calls(LocalDate from, LocalDate to, String q, int page, int size) {
        Where w = callWhere(from, to, q);
        return page("SELECT cl.called_at, cl.line, cl.phone, cl.phone_label, coalesce(cl.caller_name, nullif(trim(coalesce(cl.first_name,'') || ' ' || coalesce(cl.last_name,'')), '')) AS name, "
                        + "cl.pos_customer_ref, cl.total_visits, cl.last_visit",
                "FROM pos_call_log cl" + w.sql(), w.params(), "cl.called_at DESC, cl.id DESC", page, size,
                (rs, i) -> new CallRow(ts(rs, "called_at"), rs.getString("line"), mask(rs.getString("phone"), rs.getString("phone_label")),
                        rs.getString("name"), rs.getObject("pos_customer_ref") != null,
                        (Integer) rs.getObject("total_visits"), ts(rs, "last_visit")));
    }

    @Override
    public CallSummary callSummary(LocalDate from, LocalDate to) {
        Where w = callWhere(from, to, null);
        long[] t = jdbc.queryForObject("SELECT count(*), count(DISTINCT cl.phone), count(*) FILTER (WHERE cl.phone IS NULL), "
                        + "count(*) FILTER (WHERE cl.pos_customer_ref IS NOT NULL) FROM pos_call_log cl" + w.sql(), w.params(),
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)});
        List<CallHour> hours = jdbc.query("SELECT EXTRACT(HOUR FROM cl.called_at)::int AS hr, count(*) AS n FROM pos_call_log cl" + w.sql()
                + " GROUP BY hr ORDER BY hr", w.params(), (rs, i) -> new CallHour(rs.getInt("hr"), rs.getLong("n")));
        return new CallSummary(t[0], t[1], t[2], t[3], hours);
    }

    // ---------------------------------------------------------------------------------- service lines
    @Override
    public PageResponse<ServiceLineRow> serviceLines(Filter f, String q, boolean includeBlocked, int page, int size) {
        validate(f);
        List<String> c = new ArrayList<>();
        MapSqlParameterSource p = new MapSqlParameterSource();
        // Lines are dated by payment time, or by when the appointment was created if unpaid.
        if (f.from() != null) { c.add("coalesce(l.paid_at, l.created_at_pos) >= :from"); p.addValue("from", f.from().atStartOfDay()); }
        if (f.to() != null) { c.add("coalesce(l.paid_at, l.created_at_pos) < :to"); p.addValue("to", f.to().plusDays(1).atStartOfDay()); }
        if (f.stylistId() != null) { c.add("l.stylist_id = :stylistId"); p.addValue("stylistId", f.stylistId()); }
        if (f.status() != null) { c.add("l.status = :status"); p.addValue("status", f.status()); }
        if (q != null && !q.isBlank()) {
            String term = "%" + q.trim().toLowerCase().replace("%", "").replace("_", "") + "%";
            c.add("(lower(l.customer_name) LIKE :q OR lower(l.invoice_id) LIKE :q OR lower(l.service_name) LIKE :q OR coalesce(l.phone, '') LIKE :q)");
            p.addValue("q", term);
        }
        if (!includeBlocked) c.add("NOT l.is_blocked");
        String where = c.isEmpty() ? "" : " WHERE " + String.join(" AND ", c);
        return page("SELECT l.id, l.source, l.start_time, l.end_time, l.service_name, st.name AS stylist, l.customer_name, l.phone, l.is_walkin, l.status, "
                        + "l.invoice_id, l.pay_type, l.pay_amount, l.tip_amount, l.paid_at, l.created_at_pos",
                "FROM pos_service_line l LEFT JOIN pos_stylist st ON st.id = l.stylist_id" + where, p,
                "coalesce(l.paid_at, l.created_at_pos) DESC NULLS LAST, l.id", page, size,
                (rs, i) -> new ServiceLineRow(rs.getLong("id"), rs.getString("source"), time(rs, "start_time"), time(rs, "end_time"),
                        rs.getString("service_name"), rs.getString("stylist"), rs.getString("customer_name"), rs.getString("phone"),
                        rs.getBoolean("is_walkin"), rs.getString("status"), rs.getString("invoice_id"), rs.getString("pay_type"),
                        rs.getBigDecimal("pay_amount"), rs.getBigDecimal("tip_amount"), ts(rs, "paid_at"), ts(rs, "created_at_pos")));
    }
}
