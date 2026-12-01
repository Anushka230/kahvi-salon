package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.AnalyticsDto.CustomerStat;
import com.kahvi.salon.dto.AnalyticsDto.DailyRow;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only view of the imported POS history (pos_* tables) in the shapes the merchant dashboard already uses,
 * so history and online bookings appear together. It only ever adds appointment COUNTS: the POS exports contain no
 * payment totals for these appointments, so no revenue is derived from them.
 *
 * Status mapping (POS -> dashboard): Close = completed, Cancel = cancelled, Open = confirmed (upcoming), Progress = pending.
 * An appointment with several stylists counts once for the salon and once for each of its stylists.
 */
@Component
public class PosOverlay {

    /** Counts per status for one period or day. Cancelled bookings are never part of "bookings". */
    public record StatusCounts(long pending, long confirmed, long completed, long cancelled) {
        public long bookings() { return pending + confirmed + completed; }
        public long all() { return bookings() + cancelled; }
    }

    /** One payment taken from the POS service-line extracts (real recorded amounts and dates; lunch/closed placeholders excluded). */
    public record PosPayment(java.time.LocalDateTime paidAt, String invoiceId, String customer, String phone, String service,
                             String staff, String method, BigDecimal amount) { }

    private final NamedParameterJdbcTemplate jdbc;

    public PosOverlay(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource range(LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("from", from).addValue("to", to);
    }

    private static StatusCounts counts(long progress, long open, long close, long cancel) {
        return new StatusCounts(progress, open, close, cancel);
    }

    private static final String COUNT_COLUMNS = "count(*) FILTER (WHERE a.status = 'Progress'), count(*) FILTER (WHERE a.status = 'Open'), "
            + "count(*) FILTER (WHERE a.status = 'Close'), count(*) FILTER (WHERE a.status = 'Cancel')";

    // ------------------------------------------------------------------------------------------ totals
    public StatusCounts total() {
        return jdbc.queryForObject("SELECT " + COUNT_COLUMNS + " FROM pos_appointment a", new MapSqlParameterSource(),
                (rs, i) -> counts(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
    }

    public StatusCounts between(LocalDate from, LocalDate to) {
        return jdbc.queryForObject("SELECT " + COUNT_COLUMNS + " FROM pos_appointment a WHERE a.appt_date BETWEEN :from AND :to", range(from, to),
                (rs, i) -> counts(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
    }

    /** Appointments still ahead of the salon (status Open) on or after the given day. */
    public long upcomingFrom(LocalDate day) {
        Long n = jdbc.queryForObject("SELECT count(*) FROM pos_appointment WHERE status = 'Open' AND appt_date >= :d",
                new MapSqlParameterSource("d", day), Long.class);
        return n == null ? 0 : n;
    }

    // ------------------------------------------------------------------------------------- breakdowns
    public Map<LocalDate, StatusCounts> byDay(LocalDate from, LocalDate to) {
        Map<LocalDate, StatusCounts> out = new HashMap<>();
        jdbc.query("SELECT a.appt_date, " + COUNT_COLUMNS + " FROM pos_appointment a WHERE a.appt_date BETWEEN :from AND :to GROUP BY a.appt_date",
                range(from, to), rs -> {
                    out.put(rs.getDate(1).toLocalDate(), counts(rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5)));
                });
        return out;
    }

    /** Non-cancelled appointments per hour of day (index 0-23), by start time. */
    public long[] byHour(LocalDate from, LocalDate to) {
        long[] out = new long[24];
        jdbc.query("SELECT EXTRACT(HOUR FROM a.start_time)::int, count(*) FROM pos_appointment a WHERE a.appt_date BETWEEN :from AND :to "
                + "AND a.status <> 'Cancel' GROUP BY 1", range(from, to), rs -> { out[rs.getInt(1)] = rs.getLong(2); });
        return out;
    }

    /** Non-cancelled appointments per ISO weekday (index 1 = Monday .. 7 = Sunday). */
    public long[] byWeekday(LocalDate from, LocalDate to) {
        long[] out = new long[8];
        jdbc.query("SELECT EXTRACT(ISODOW FROM a.appt_date)::int, count(*) FROM pos_appointment a WHERE a.appt_date BETWEEN :from AND :to "
                + "AND a.status <> 'Cancel' GROUP BY 1", range(from, to), rs -> { out[rs.getInt(1)] = rs.getLong(2); });
        return out;
    }

    /** stylist name -> {bookings (non-cancelled), completed, cancelled}. Only stylists with activity in the period. */
    public Map<String, long[]> byStylist(LocalDate from, LocalDate to) {
        Map<String, long[]> out = new LinkedHashMap<>();
        jdbc.query("SELECT st.name, count(*) FILTER (WHERE a.status <> 'Cancel'), count(*) FILTER (WHERE a.status = 'Close'), "
                + "count(*) FILTER (WHERE a.status = 'Cancel') FROM pos_appointment a "
                + "JOIN pos_appointment_stylist ps ON ps.appointment_id = a.id JOIN pos_stylist st ON st.id = ps.stylist_id "
                + "WHERE a.appt_date BETWEEN :from AND :to GROUP BY st.name", range(from, to),
                rs -> { out.put(rs.getString(1), new long[]{rs.getLong(2), rs.getLong(3), rs.getLong(4)}); });
        return out;
    }

    /** service name -> non-cancelled appointments that included it. */
    public Map<String, Long> byService(LocalDate from, LocalDate to) {
        Map<String, Long> out = new LinkedHashMap<>();
        jdbc.query("SELECT sv.service_name, count(*) FROM pos_appointment a JOIN pos_appointment_service sv ON sv.appointment_id = a.id "
                + "WHERE a.appt_date BETWEEN :from AND :to AND a.status <> 'Cancel' GROUP BY sv.service_name", range(from, to),
                rs -> { out.put(rs.getString(1), rs.getLong(2)); });
        return out;
    }

    /** {unique customers with a non-cancelled appointment in the period, of which first-ever visit is inside the period}. */
    public long[] customers(LocalDate from, LocalDate to) {
        return jdbc.queryForObject("SELECT count(*), count(*) FILTER (WHERE first_visit >= :from) FROM ("
                + "SELECT a.customer_id, (SELECT min(f.appt_date) FROM pos_appointment f WHERE f.customer_id = a.customer_id) AS first_visit "
                + "FROM pos_appointment a WHERE a.appt_date BETWEEN :from AND :to AND a.status <> 'Cancel' GROUP BY a.customer_id) t",
                range(from, to), (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)});
    }

    /** Most frequent customers in the period. Phone numbers are masked. */
    public List<CustomerStat> topCustomers(LocalDate from, LocalDate to, int limit) {
        return jdbc.query("SELECT c.full_name, c.phone, count(*) AS n FROM pos_appointment a JOIN pos_customer c ON c.id = a.customer_id "
                + "WHERE a.appt_date BETWEEN :from AND :to AND a.status <> 'Cancel' GROUP BY c.id, c.full_name, c.phone "
                + "ORDER BY n DESC, c.full_name LIMIT :limit", range(from, to).addValue("limit", limit),
                (rs, i) -> new CustomerStat(rs.getString(1), mask(rs.getString(2)), null, rs.getLong(3), BigDecimal.ZERO));
    }

    // ----------------------------------------------------------------------------------------- daily
    /** Every appointment of one day, in the dashboard's row shape (no price or payment: the POS export has none). */
    public List<DailyRow> dailyRows(LocalDate day) {
        return jdbc.query("SELECT a.id, a.start_time, a.status, c.full_name, c.phone, "
                + "(SELECT string_agg(sv.service_name, ', ' ORDER BY sv.service_name) FROM pos_appointment_service sv WHERE sv.appointment_id = a.id), "
                + "(SELECT string_agg(st.name, ', ' ORDER BY st.name) FROM pos_appointment_stylist ps JOIN pos_stylist st ON st.id = ps.stylist_id WHERE ps.appointment_id = a.id) "
                + "FROM pos_appointment a JOIN pos_customer c ON c.id = a.customer_id WHERE a.appt_date = :d ORDER BY a.start_time, a.id",
                new MapSqlParameterSource("d", day),
                (rs, i) -> new DailyRow(rs.getTime(2).toLocalTime().toString(), "POS-" + rs.getLong(1), rs.getString(4), mask(rs.getString(5)),
                        rs.getString(6), rs.getString(7), dashboardStatus(rs.getString(3)), null, BigDecimal.ZERO, null, "UNPAID"));
    }

    /** Appointment count by dashboard status name for the daily-report header. */
    public static String dashboardStatus(String posStatus) {
        return switch (posStatus) {
            case "Close" -> "COMPLETED";
            case "Cancel" -> "CANCELLED";
            case "Open" -> "CONFIRMED";
            default -> "PENDING";   // Progress
        };
    }

    private static String mask(String phone) {
        return phone == null ? null : phone.length() >= 4 ? "***-***-" + phone.substring(phone.length() - 4) : "***";
    }

    // -------------------------------------------------------------------------------------- payments
    /**
     * One row per POS invoice. The service sheets repeat the invoice's total on every service line, so lines are grouped by
     * invoice and the amount is counted once. Several services on one invoice are joined; several stylists show as "Multiple stylists".
     */
    private static final String INVOICES = "SELECT min(l.paid_at) AS paid_at, l.invoice_id, min(l.customer_name) AS customer, min(l.phone) AS phone, "
            + "string_agg(DISTINCT l.service_name, ', ' ORDER BY l.service_name) AS service, "
            + "CASE WHEN count(DISTINCT st.name) = 0 THEN NULL WHEN count(DISTINCT st.name) = 1 THEN min(st.name) ELSE 'Multiple stylists' END AS staff, "
            + "min(coalesce(l.pay_type, 'UNKNOWN')) AS method, max(l.pay_amount) AS amount "
            + "FROM pos_service_line l LEFT JOIN pos_stylist st ON st.id = l.stylist_id "
            + "WHERE l.pay_amount IS NOT NULL AND l.paid_at IS NOT NULL AND l.invoice_id IS NOT NULL "
            + "AND coalesce(l.customer_name, '') !~* '(break|lunch|closed|holiday)' AND coalesce(l.customer_name, '') !~ '^\\s*\\*' GROUP BY l.invoice_id";

    private static PosPayment payment(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new PosPayment(rs.getTimestamp(1).toLocalDateTime(), rs.getString(2), rs.getString(3), mask(rs.getString(4)), rs.getString(5),
                rs.getString(6), rs.getString(7), rs.getBigDecimal(8));
    }

    /** Invoices paid inside the range, oldest first (the extracts hold only a few hundred lines in total). */
    public List<PosPayment> payments(LocalDate from, LocalDate to) {
        return jdbc.query("SELECT * FROM (" + INVOICES + ") i WHERE i.paid_at >= :from AND i.paid_at < :to ORDER BY i.paid_at, i.invoice_id",
                new MapSqlParameterSource("from", from.atStartOfDay()).addValue("to", to.plusDays(1).atStartOfDay()), (rs, n) -> payment(rs));
    }

    public BigDecimal paymentsTotal() {
        BigDecimal t = jdbc.queryForObject("SELECT coalesce(sum(i.amount), 0) FROM (" + INVOICES + ") i", new MapSqlParameterSource(), BigDecimal.class);
        return t == null ? BigDecimal.ZERO : t;
    }

    public BigDecimal paymentsOn(LocalDate day) {
        return payments(day, day).stream().map(PosPayment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
