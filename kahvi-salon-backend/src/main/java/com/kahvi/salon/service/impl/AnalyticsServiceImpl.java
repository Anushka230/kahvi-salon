package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AnalyticsDto.*;
import com.kahvi.salon.entity.Appointment;
import com.kahvi.salon.entity.AppointmentStatus;
import com.kahvi.salon.entity.Payment;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.PaymentRepository;
import com.kahvi.salon.service.AnalyticsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Aggregates in Java over the appointments of the requested period (a single salon's volume is small). All hour/day
 * bucketing uses the salon's own time zone. Cancelled bookings never count as "bookings" in the charts, and revenue is the
 * sum of payments that were really recorded and not refunded, attributed to the appointment's date/hour.
 */
@Service
@Transactional(readOnly = true)
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final int MAX_DAYS = 366;

    private final AppointmentRepository appointments;
    private final com.kahvi.salon.repository.StaffRepository staffRepo;
    private final PaymentRepository payments;
    private final SalonProperties props;
    private final Clock clock;

    public AnalyticsServiceImpl(AppointmentRepository appointments, com.kahvi.salon.repository.StaffRepository staffRepo, PaymentRepository payments, SalonProperties props, Clock clock) {
        this.appointments = appointments;
        this.staffRepo = staffRepo;
        this.payments = payments;
        this.props = props;
        this.clock = clock;
    }

    private ZoneId zone() { return props.timezone(); }

    private List<Appointment> load(LocalDate from, LocalDate toInclusive) {
        Instant a = from.atStartOfDay(zone()).toInstant();
        Instant b = toInclusive.plusDays(1).atStartOfDay(zone()).toInstant();
        return appointments.findByStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(a, b);
    }

    private Map<UUID, List<Payment>> paymentsByAppointment(List<Appointment> list) {
        if (list.isEmpty()) return Map.of();
        List<UUID> ids = list.stream().map(Appointment::getId).toList();
        return payments.activeForAppointments(ids).stream().collect(Collectors.groupingBy(p -> p.getAppointment().getId()));
    }

    private static BigDecimal sum(List<Payment> ps) {
        return ps == null ? BigDecimal.ZERO : ps.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean counts(Appointment a) { return a.getStatus() != AppointmentStatus.CANCELLED; }

    // ------------------------------------------------------------------ overview
    @Override
    public Overview overview(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock.withZone(zone()));
        if (to == null) to = today;
        if (from == null) from = to.minusDays(29);
        if (from.isAfter(to)) throw new BusinessRuleException("The start date must be on or before the end date.");
        if (java.time.temporal.ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) throw new BusinessRuleException("Please choose a period of at most one year.");

        List<Appointment> all = load(from, to);
        Map<UUID, List<Payment>> pay = paymentsByAppointment(all);
        List<Appointment> live = all.stream().filter(AnalyticsServiceImpl::counts).toList();

        BigDecimal revenue = BigDecimal.ZERO;
        for (Appointment a : all) revenue = revenue.add(sum(pay.get(a.getId())));
        long paidCount = all.stream().filter(a -> pay.containsKey(a.getId())).count();
        BigDecimal avg = paidCount == 0 ? BigDecimal.ZERO : revenue.divide(BigDecimal.valueOf(paidCount), 2, RoundingMode.HALF_UP);

        // customers: new = their very first appointment is inside this period
        Set<UUID> customerIds = live.stream().map(a -> a.getCustomer().getId()).collect(Collectors.toSet());
        Map<UUID, Instant> firstEver = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (Object[] row : appointments.firstAppointmentForCustomers(customerIds)) firstEver.put((UUID) row[0], (Instant) row[1]);
        }
        Instant periodStart = from.atStartOfDay(zone()).toInstant();
        long newC = customerIds.stream().filter(id -> firstEver.getOrDefault(id, periodStart).compareTo(periodStart) >= 0).count();

        Kpis kpis = new Kpis(live.size(), count(all, AppointmentStatus.COMPLETED), count(all, AppointmentStatus.CANCELLED),
                count(all, AppointmentStatus.NO_SHOW), revenue, avg, customerIds.size(), newC, customerIds.size() - newC);

        // by day
        Map<LocalDate, long[]> dayBookings = new TreeMap<>();
        Map<LocalDate, BigDecimal> dayRevenue = new HashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) dayBookings.put(d, new long[1]);
        for (Appointment a : all) {
            LocalDate d = a.getStartAt().atZone(zone()).toLocalDate();
            if (counts(a)) dayBookings.get(d)[0]++;
            dayRevenue.merge(d, sum(pay.get(a.getId())), BigDecimal::add);
        }
        List<DayPoint> byDay = dayBookings.entrySet().stream()
                .map(e -> new DayPoint(e.getKey(), e.getValue()[0], dayRevenue.getOrDefault(e.getKey(), BigDecimal.ZERO))).toList();

        // by hour of day
        long[] hourCount = new long[24];
        BigDecimal[] hourRev = new BigDecimal[24];
        Arrays.fill(hourRev, BigDecimal.ZERO);
        for (Appointment a : all) {
            int h = a.getStartAt().atZone(zone()).getHour();
            if (counts(a)) hourCount[h]++;
            hourRev[h] = hourRev[h].add(sum(pay.get(a.getId())));
        }
        List<HourPoint> byHour = new ArrayList<>();
        for (int h = 0; h < 24; h++) byHour.add(new HourPoint(h, hourCount[h], hourRev[h]));
        Integer peakHour = byHour.stream().filter(h -> h.bookings() > 0 || h.revenue().signum() > 0)
                .max(Comparator.comparing((HourPoint h) -> h.revenue()).thenComparingLong(HourPoint::bookings)).map(HourPoint::hour).orElse(null);

        // by weekday (Mon=1 .. Sun=7)
        long[] wdCount = new long[8];
        BigDecimal[] wdRev = new BigDecimal[8];
        Arrays.fill(wdRev, BigDecimal.ZERO);
        for (Appointment a : all) {
            int w = a.getStartAt().atZone(zone()).getDayOfWeek().getValue();
            if (counts(a)) wdCount[w]++;
            wdRev[w] = wdRev[w].add(sum(pay.get(a.getId())));
        }
        List<WeekdayPoint> byWeekday = new ArrayList<>();
        for (int w = 1; w <= 7; w++) byWeekday.add(new WeekdayPoint(w, DayOfWeek.of(w).getDisplayName(TextStyle.FULL, Locale.ENGLISH), wdCount[w], wdRev[w]));
        String peakWeekday = byWeekday.stream().filter(w -> w.bookings() > 0 || w.revenue().signum() > 0)
                .max(Comparator.comparing((WeekdayPoint w) -> w.revenue()).thenComparingLong(WeekdayPoint::bookings)).map(WeekdayPoint::name).orElse(null);

        return new Overview(from, to, kpis, byDay, byHour, byWeekday, serviceStats(all, pay), staffStats(all, pay), methodStats(all, pay),
                topCustomers(all, pay), peakHour, peakWeekday);
    }

    private static long count(List<Appointment> l, AppointmentStatus s) { return l.stream().filter(a -> a.getStatus() == s).count(); }

    private List<ServiceStat> serviceStats(List<Appointment> all, Map<UUID, List<Payment>> pay) {
        Map<String, ServiceAcc> m = new LinkedHashMap<>();
        for (Appointment a : all) {
            ServiceAcc acc = m.computeIfAbsent(a.getService().getName(), k -> new ServiceAcc(a.getService().getCategory().getName()));
            if (counts(a)) acc.bookings++;
            acc.revenue = acc.revenue.add(sum(pay.get(a.getId())));
        }
        return m.entrySet().stream().map(e -> new ServiceStat(e.getKey(), e.getValue().category, e.getValue().bookings, e.getValue().revenue))
                .sorted(Comparator.comparingLong(ServiceStat::bookings).reversed().thenComparing(ServiceStat::name)).toList();
    }

    private static final class ServiceAcc {
        final String category; long bookings; BigDecimal revenue = BigDecimal.ZERO;
        ServiceAcc(String category) { this.category = category; }
    }

    private List<StaffStat> staffStats(List<Appointment> all, Map<UUID, List<Payment>> pay) {
        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> rev = new HashMap<>();
        staffRepo.findAll().stream().filter(com.kahvi.salon.entity.Staff::isActive).forEach(st -> counts.put(st.getFullName(), new long[3]));   // every active specialist is listed, even with no bookings yet
        for (Appointment a : all) {
            long[] c = counts.computeIfAbsent(a.getStaff().getFullName(), k -> new long[3]);
            if (counts(a)) c[0]++;
            if (a.getStatus() == AppointmentStatus.COMPLETED) c[1]++;
            if (a.getStatus() == AppointmentStatus.CANCELLED) c[2]++;
            rev.merge(a.getStaff().getFullName(), sum(pay.get(a.getId())), BigDecimal::add);
        }
        return counts.entrySet().stream().map(e -> new StaffStat(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], rev.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .sorted(Comparator.comparingLong(StaffStat::bookings).reversed().thenComparing(StaffStat::name)).toList();
    }

    private List<MethodStat> methodStats(List<Appointment> all, Map<UUID, List<Payment>> pay) {
        Map<String, long[]> n = new TreeMap<>();
        Map<String, BigDecimal> amt = new HashMap<>();
        for (Appointment a : all) {
            for (Payment p : pay.getOrDefault(a.getId(), List.of())) {
                n.computeIfAbsent(p.getMethod(), k -> new long[1])[0]++;
                amt.merge(p.getMethod(), p.getAmount(), BigDecimal::add);
            }
        }
        return n.entrySet().stream().map(e -> new MethodStat(e.getKey(), e.getValue()[0], amt.get(e.getKey()))).toList();
    }

    private List<CustomerStat> topCustomers(List<Appointment> all, Map<UUID, List<Payment>> pay) {
        Map<UUID, Appointment> sample = new HashMap<>();
        Map<UUID, long[]> n = new HashMap<>();
        Map<UUID, BigDecimal> spent = new HashMap<>();
        for (Appointment a : all) {
            UUID id = a.getCustomer().getId();
            sample.putIfAbsent(id, a);
            if (counts(a)) n.computeIfAbsent(id, k -> new long[1])[0]++;
            spent.merge(id, sum(pay.get(a.getId())), BigDecimal::add);
        }
        return sample.entrySet().stream()
                .map(e -> new CustomerStat(e.getValue().getCustomer().getFullName(), e.getValue().getCustomer().getPhone(), e.getValue().getCustomer().getEmail(),
                        n.getOrDefault(e.getKey(), new long[1])[0], spent.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .filter(c -> c.bookings() > 0)
                .sorted(Comparator.comparing(CustomerStat::spent).reversed().thenComparing(Comparator.comparingLong(CustomerStat::bookings).reversed()))
                .limit(10).toList();
    }

    // ------------------------------------------------------------------ month calendar
    @Override
    public CalendarMonth calendar(YearMonth month) {
        List<Appointment> list = load(month.atDay(1), month.atEndOfMonth());
        Map<LocalDate, long[]> m = new TreeMap<>();
        for (int d = 1; d <= month.lengthOfMonth(); d++) m.put(month.atDay(d), new long[5]);
        for (Appointment a : list) {
            long[] c = m.get(a.getStartAt().atZone(zone()).toLocalDate());
            switch (a.getStatus()) {
                case PENDING -> c[0]++;
                case CONFIRMED -> c[1]++;
                case COMPLETED -> c[2]++;
                case CANCELLED -> c[3]++;
                case NO_SHOW -> c[4]++;
            }
        }
        return new CalendarMonth(month.toString(), m.entrySet().stream()
                .map(e -> new CalendarDay(e.getKey(), e.getValue()[0] + e.getValue()[1] + e.getValue()[2] + e.getValue()[4], e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], e.getValue()[3], e.getValue()[4])).toList());
    }

    // ------------------------------------------------------------------ daily report
    @Override
    public DailyReport daily(LocalDate date) {
        if (date == null) date = LocalDate.now(clock.withZone(zone()));
        List<Appointment> all = load(date, date);
        Map<UUID, List<Payment>> pay = paymentsByAppointment(all);
        BigDecimal revenue = BigDecimal.ZERO;
        List<DailyRow> rows = new ArrayList<>();
        for (Appointment a : all) {
            BigDecimal paid = sum(pay.get(a.getId()));
            revenue = revenue.add(paid);
            String via = pay.getOrDefault(a.getId(), List.of()).stream().map(Payment::getMethod).distinct().collect(Collectors.joining(", "));
            rows.add(new DailyRow(a.getStartAt().atZone(zone()).toLocalTime().toString(), a.getReferenceNumber(), a.getCustomer().getFullName(),
                    a.getCustomer().getPhone(), a.getService().getName(), a.getStaff().getFullName(), a.getStatus().name(), a.getPriceSnapshot(), paid,
                    via.isEmpty() ? null : via, a.getPaymentStatus().name()));
        }
        return new DailyReport(date, all.stream().filter(AnalyticsServiceImpl::counts).count(), count(all, AppointmentStatus.COMPLETED),
                count(all, AppointmentStatus.CANCELLED), count(all, AppointmentStatus.NO_SHOW), revenue, methodStats(all, pay), serviceStats(all, pay), rows);
    }
}
