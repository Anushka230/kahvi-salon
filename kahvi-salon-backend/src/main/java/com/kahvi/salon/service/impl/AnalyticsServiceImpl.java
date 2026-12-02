package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AnalyticsDto.*;
import com.kahvi.salon.entity.Appointment;
import com.kahvi.salon.entity.Customer;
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

    /** Longest period one analytics call covers. Large enough for the imported history (2015 onward) to be shown as "All time". */
    private static final int MAX_DAYS = 6_000;

    private final AppointmentRepository appointments;
    private final com.kahvi.salon.repository.StaffRepository staffRepo;
    private final PaymentRepository payments;
    private final SalonProperties props;
    private final Clock clock;
    private final PosOverlay pos;

    public AnalyticsServiceImpl(AppointmentRepository appointments, com.kahvi.salon.repository.StaffRepository staffRepo, PaymentRepository payments, SalonProperties props, Clock clock, PosOverlay pos) {
        this.appointments = appointments;
        this.staffRepo = staffRepo;
        this.payments = payments;
        this.props = props;
        this.clock = clock;
        this.pos = pos;
    }

    private ZoneId zone() { return props.timezone(); }

    private List<Appointment> load(LocalDate from, LocalDate toInclusive) {
        Instant a = from.atStartOfDay(zone()).toInstant();
        Instant b = toInclusive.plusDays(1).atStartOfDay(zone()).toInstant();
        return appointments.findByStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(a, b);
    }

    private List<Payment> collected(LocalDate from, LocalDate toInclusive) {
        return payments.collectedBetween(from.atStartOfDay(zone()).toInstant(), toInclusive.plusDays(1).atStartOfDay(zone()).toInstant());
    }

    private static BigDecimal sum(List<Payment> ps) {
        return ps == null ? BigDecimal.ZERO : ps.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean counts(Appointment a) { return a.getStatus() != AppointmentStatus.CANCELLED; }

    private LocalDate dateOf(Payment p) { return p.getRecordedAt().atZone(zone()).toLocalDate(); }

    private PaymentRow row(Payment p) {
        Appointment a = p.getAppointment();
        return new PaymentRow(p.getRecordedAt().atZone(zone()).toOffsetDateTime(), a.getReferenceNumber(), a.getCustomer().getFullName(), a.getCustomer().getPhone(),
                a.getService().getName(), a.getStaff().getFullName(), p.getMethod(), p.getAmount());
    }

    // ------------------------------------------------------------------ overview
    @Override
    public Overview overview(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock.withZone(zone()));
        if (to == null) to = today;
        if (from == null) from = to.minusDays(29);
        if (from.isAfter(to)) throw new BusinessRuleException("The start date must be on or before the end date.");
        if (java.time.temporal.ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) throw new BusinessRuleException("Please choose a period of at most 16 years.");

        List<Appointment> all = load(from, to);               // bookings: by appointment date
        List<Payment> paid = collected(from, to);              // revenue: money collected, by the day/hour it was recorded
        List<Appointment> live = all.stream().filter(AnalyticsServiceImpl::counts).toList();

        List<PosOverlay.PosPayment> posPaid = pos.payments(from, to);   // payments imported from the POS extracts
        long paymentCount = paid.size() + posPaid.size();
        BigDecimal revenue = sum(paid).add(sumPos(posPaid));
        BigDecimal avg = paymentCount == 0 ? BigDecimal.ZERO : revenue.divide(BigDecimal.valueOf(paymentCount), 2, RoundingMode.HALF_UP);

        Set<UUID> customerIds = live.stream().map(a -> a.getCustomer().getId()).collect(Collectors.toSet());
        Map<UUID, Instant> firstEver = new HashMap<>();
        if (!customerIds.isEmpty()) {
            for (Object[] row : appointments.firstAppointmentForCustomers(customerIds)) firstEver.put((UUID) row[0], (Instant) row[1]);
        }
        Instant periodStart = from.atStartOfDay(zone()).toInstant();
        long newC = customerIds.stream().filter(id -> firstEver.getOrDefault(id, periodStart).compareTo(periodStart) >= 0).count();

        // Appointments imported from the POS are merged in as counts only (they carry no payments, so revenue is unchanged).
        PosOverlay.StatusCounts hist = pos.between(from, to);
        long[] histCustomers = pos.customers(from, to);
        long uniqueCustomers = customerIds.size() + histCustomers[0];
        long newCustomers = newC + histCustomers[1];
        Kpis kpis = new Kpis(live.size() + hist.bookings(), count(all, AppointmentStatus.COMPLETED) + hist.completed(),
                count(all, AppointmentStatus.CANCELLED) + hist.cancelled(), count(all, AppointmentStatus.NO_SHOW), revenue, avg, paymentCount,
                uniqueCustomers, newCustomers, uniqueCustomers - newCustomers);

        // by day
        Map<LocalDate, long[]> dayBookings = new TreeMap<>();
        Map<LocalDate, BigDecimal> dayRevenue = new HashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) dayBookings.put(d, new long[1]);
        for (Appointment a : live) dayBookings.get(a.getStartAt().atZone(zone()).toLocalDate())[0]++;
        for (Payment p : paid) dayRevenue.merge(dateOf(p), p.getAmount(), BigDecimal::add);
        for (PosOverlay.PosPayment p : posPaid) dayRevenue.merge(p.paidAt().toLocalDate(), p.amount(), BigDecimal::add);
        pos.byDay(from, to).forEach((d, c) -> { long[] slot = dayBookings.get(d); if (slot != null) slot[0] += c.bookings(); });
        List<DayPoint> byDay = dayBookings.entrySet().stream()
                .map(e -> new DayPoint(e.getKey(), e.getValue()[0], dayRevenue.getOrDefault(e.getKey(), BigDecimal.ZERO))).toList();

        // by hour of day
        long[] hourCount = new long[24];
        BigDecimal[] hourRev = new BigDecimal[24];
        Arrays.fill(hourRev, BigDecimal.ZERO);
        for (Appointment a : live) hourCount[a.getStartAt().atZone(zone()).getHour()]++;
        long[] histHours = pos.byHour(from, to);
        for (int h = 0; h < 24; h++) hourCount[h] += histHours[h];
        for (Payment p : paid) { int h = p.getRecordedAt().atZone(zone()).getHour(); hourRev[h] = hourRev[h].add(p.getAmount()); }
        for (PosOverlay.PosPayment p : posPaid) { int h = p.paidAt().getHour(); hourRev[h] = hourRev[h].add(p.amount()); }
        List<HourPoint> byHour = new ArrayList<>();
        for (int h = 0; h < 24; h++) byHour.add(new HourPoint(h, hourCount[h], hourRev[h]));
        Integer peakHour = byHour.stream().filter(h -> h.bookings() > 0 || h.revenue().signum() > 0)
                .max(Comparator.comparing((HourPoint h) -> h.revenue()).thenComparingLong(HourPoint::bookings)).map(HourPoint::hour).orElse(null);

        // by weekday (Mon=1 .. Sun=7)
        long[] wdCount = new long[8];
        BigDecimal[] wdRev = new BigDecimal[8];
        Arrays.fill(wdRev, BigDecimal.ZERO);
        for (Appointment a : live) wdCount[a.getStartAt().atZone(zone()).getDayOfWeek().getValue()]++;
        long[] histWeekdays = pos.byWeekday(from, to);
        for (int w = 1; w <= 7; w++) wdCount[w] += histWeekdays[w];
        for (Payment p : paid) { int w = p.getRecordedAt().atZone(zone()).getDayOfWeek().getValue(); wdRev[w] = wdRev[w].add(p.getAmount()); }
        for (PosOverlay.PosPayment p : posPaid) { int w = p.paidAt().getDayOfWeek().getValue(); wdRev[w] = wdRev[w].add(p.amount()); }
        List<WeekdayPoint> byWeekday = new ArrayList<>();
        for (int w = 1; w <= 7; w++) byWeekday.add(new WeekdayPoint(w, DayOfWeek.of(w).getDisplayName(TextStyle.FULL, Locale.ENGLISH), wdCount[w], wdRev[w]));
        String peakWeekday = byWeekday.stream().filter(w -> w.bookings() > 0 || w.revenue().signum() > 0)
                .max(Comparator.comparing((WeekdayPoint w) -> w.revenue()).thenComparingLong(WeekdayPoint::bookings)).map(WeekdayPoint::name).orElse(null);

        List<PaymentRow> recent = new ArrayList<>(paid.stream().map(this::row).toList());
        posPaid.forEach(p -> recent.add(posRow(p)));
        recent.sort(Comparator.comparing(PaymentRow::recordedAt));
        Collections.reverse(recent);   // newest first
        return new Overview(from, to, kpis, byDay, byHour, byWeekday, mergeServices(serviceStats(all, paid), pos.byService(from, to), posPaid),
                mergeStaff(staffStats(all, paid), pos.byStylist(from, to), posPaid), mergeMethods(methodStats(paid), posPaid),
                mergeCustomers(topCustomers(all, paid), pos.topCustomers(from, to, 10)), peakHour, peakWeekday, recent.size() > 200 ? recent.subList(0, 200) : recent);
    }

    /** Adds the services of appointments imported from the POS (own rows, or onto a catalog row with the same name). */
    private static List<ServiceStat> mergeServices(List<ServiceStat> live, Map<String, Long> imported, List<PosOverlay.PosPayment> posPaid) {
        Map<String, ServiceStat> m = new LinkedHashMap<>();
        live.forEach(x -> m.put(x.name(), x));
        imported.forEach((name, n) -> m.merge(name, new ServiceStat(name, "Imported by POS", n, BigDecimal.ZERO),
                (a, b) -> new ServiceStat(a.name(), a.category(), a.bookings() + b.bookings(), a.revenue())));
        for (PosOverlay.PosPayment p : posPaid) {
            m.merge(p.service(), new ServiceStat(p.service(), "Imported by POS", 0, p.amount()),
                    (a, b) -> new ServiceStat(a.name(), a.category(), a.bookings(), a.revenue().add(b.revenue())));
        }
        return m.values().stream().sorted(Comparator.comparing(ServiceStat::revenue).reversed()
                .thenComparing(Comparator.comparingLong(ServiceStat::bookings).reversed()).thenComparing(ServiceStat::name)).toList();
    }

    /** Adds the stylists of imported appointments (same name = same row). */
    private static List<StaffStat> mergeStaff(List<StaffStat> live, Map<String, long[]> imported, List<PosOverlay.PosPayment> posPaid) {
        Map<String, StaffStat> m = new LinkedHashMap<>();
        live.forEach(x -> m.put(x.name(), x));
        imported.forEach((name, c) -> m.merge(name, new StaffStat(name, c[0], c[1], c[2], BigDecimal.ZERO),
                (a, b) -> new StaffStat(a.name(), a.bookings() + b.bookings(), a.completed() + b.completed(), a.cancelled() + b.cancelled(), a.revenue())));
        for (PosOverlay.PosPayment p : posPaid) {
            if (p.staff() == null) continue;
            m.merge(p.staff(), new StaffStat(p.staff(), 0, 0, 0, p.amount()),
                    (a, b) -> new StaffStat(a.name(), a.bookings(), a.completed(), a.cancelled(), a.revenue().add(b.revenue())));
        }
        return m.values().stream().sorted(Comparator.comparing(StaffStat::revenue).reversed()
                .thenComparing(Comparator.comparingLong(StaffStat::bookings).reversed()).thenComparing(StaffStat::name)).toList();
    }

    private static BigDecimal sumPos(List<PosOverlay.PosPayment> ps) {
        return ps.stream().map(PosOverlay.PosPayment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private PaymentRow posRow(PosOverlay.PosPayment p) {
        return new PaymentRow(p.paidAt().atZone(zone()).toOffsetDateTime(), p.invoiceId() == null ? "POS" : "POS-" + p.invoiceId(),
                p.customer() == null ? "POS customer" : p.customer(), p.phone(), p.service(), p.staff() == null ? "—" : p.staff(), p.method(), p.amount());
    }

    private static List<MethodStat> mergeMethods(List<MethodStat> live, List<PosOverlay.PosPayment> posPaid) {
        Map<String, MethodStat> m = new TreeMap<>();
        live.forEach(x -> m.put(x.method(), x));
        for (PosOverlay.PosPayment p : posPaid) {
            m.merge(p.method(), new MethodStat(p.method(), 1, p.amount()),
                    (a, b) -> new MethodStat(a.method(), a.payments() + b.payments(), a.amount().add(b.amount())));
        }
        return new ArrayList<>(m.values());
    }

    private static List<CustomerStat> mergeCustomers(List<CustomerStat> live, List<CustomerStat> imported) {
        List<CustomerStat> all = new ArrayList<>(live);
        all.addAll(imported);
        return all.stream().sorted(Comparator.comparing(CustomerStat::spent).reversed()
                .thenComparing(Comparator.comparingLong(CustomerStat::bookings).reversed())).limit(10).toList();
    }

    private static long count(List<Appointment> l, AppointmentStatus s) { return l.stream().filter(a -> a.getStatus() == s).count(); }

    private List<ServiceStat> serviceStats(List<Appointment> all, List<Payment> paid) {
        Map<String, ServiceAcc> m = new LinkedHashMap<>();
        for (Appointment a : all) {
            ServiceAcc acc = m.computeIfAbsent(a.getService().getName(), k -> new ServiceAcc(a.getService().getCategory().getName()));
            if (counts(a)) acc.bookings++;
        }
        for (Payment p : paid) {
            Appointment a = p.getAppointment();
            ServiceAcc acc = m.computeIfAbsent(a.getService().getName(), k -> new ServiceAcc(a.getService().getCategory().getName()));
            acc.revenue = acc.revenue.add(p.getAmount());
        }
        return m.entrySet().stream().map(e -> new ServiceStat(e.getKey(), e.getValue().category, e.getValue().bookings, e.getValue().revenue))
                .sorted(Comparator.comparing(ServiceStat::revenue).reversed().thenComparing(Comparator.comparingLong(ServiceStat::bookings).reversed()).thenComparing(ServiceStat::name)).toList();
    }

    private static final class ServiceAcc {
        final String category; long bookings; BigDecimal revenue = BigDecimal.ZERO;
        ServiceAcc(String category) { this.category = category; }
    }

    private List<StaffStat> staffStats(List<Appointment> all, List<Payment> paid) {
        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, BigDecimal> rev = new HashMap<>();
        staffRepo.findAll().stream().filter(com.kahvi.salon.entity.Staff::isActive).forEach(st -> counts.put(st.getFullName(), new long[3]));   // every active specialist is listed
        for (Appointment a : all) {
            long[] c = counts.computeIfAbsent(a.getStaff().getFullName(), k -> new long[3]);
            if (counts(a)) c[0]++;
            if (a.getStatus() == AppointmentStatus.COMPLETED) c[1]++;
            if (a.getStatus() == AppointmentStatus.CANCELLED) c[2]++;
        }
        for (Payment p : paid) {
            String name = p.getAppointment().getStaff().getFullName();
            counts.computeIfAbsent(name, k -> new long[3]);
            rev.merge(name, p.getAmount(), BigDecimal::add);
        }
        return counts.entrySet().stream().map(e -> new StaffStat(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], rev.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .sorted(Comparator.comparing(StaffStat::revenue).reversed().thenComparing(Comparator.comparingLong(StaffStat::bookings).reversed()).thenComparing(StaffStat::name)).toList();
    }

    private List<MethodStat> methodStats(List<Payment> paid) {
        Map<String, long[]> n = new TreeMap<>();
        Map<String, BigDecimal> amt = new HashMap<>();
        for (Payment p : paid) {
            n.computeIfAbsent(p.getMethod(), k -> new long[1])[0]++;
            amt.merge(p.getMethod(), p.getAmount(), BigDecimal::add);
        }
        return n.entrySet().stream().map(e -> new MethodStat(e.getKey(), e.getValue()[0], amt.get(e.getKey()))).toList();
    }

    private List<CustomerStat> topCustomers(List<Appointment> all, List<Payment> paid) {
        Map<UUID, Customer> who = new HashMap<>();
        Map<UUID, long[]> n = new HashMap<>();
        Map<UUID, BigDecimal> spent = new HashMap<>();
        for (Appointment a : all) {
            who.putIfAbsent(a.getCustomer().getId(), a.getCustomer());
            if (counts(a)) n.computeIfAbsent(a.getCustomer().getId(), k -> new long[1])[0]++;
        }
        for (Payment p : paid) {
            Customer c = p.getAppointment().getCustomer();
            who.putIfAbsent(c.getId(), c);
            spent.merge(c.getId(), p.getAmount(), BigDecimal::add);
        }
        return who.entrySet().stream()
                .map(e -> new CustomerStat(e.getValue().getFullName(), e.getValue().getPhone(), e.getValue().getEmail(),
                        n.getOrDefault(e.getKey(), new long[1])[0], spent.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .filter(c -> c.bookings() > 0 || c.spent().signum() > 0)
                .sorted(Comparator.comparing(CustomerStat::spent).reversed().thenComparing(Comparator.comparingLong(CustomerStat::bookings).reversed()))
                .limit(10).toList();
    }

    // ------------------------------------------------------------------ month calendar
    @Override
    public CalendarMonth calendar(YearMonth month) {
        List<Appointment> list = load(month.atDay(1), month.atEndOfMonth());
        Map<LocalDate, long[]> m = new TreeMap<>();
        for (int d = 1; d <= month.lengthOfMonth(); d++) m.put(month.atDay(d), new long[5]);
        pos.byDay(month.atDay(1), month.atEndOfMonth()).forEach((d, h) -> {   // appointments imported from the POS
            long[] c = m.get(d);
            if (c != null) { c[0] += h.pending(); c[1] += h.confirmed(); c[2] += h.completed(); c[3] += h.cancelled(); }
        });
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
        List<Payment> paid = collected(date, date);   // "collected" = money recorded on this day, whichever day the appointment is on
        Map<UUID, BigDecimal> perAppointment = new HashMap<>();
        Map<UUID, Set<String>> methods = new HashMap<>();
        if (!all.isEmpty()) {
            for (Payment p : this.payments.activeForAppointments(all.stream().map(Appointment::getId).toList())) {
                perAppointment.merge(p.getAppointment().getId(), p.getAmount(), BigDecimal::add);
                methods.computeIfAbsent(p.getAppointment().getId(), k -> new TreeSet<>()).add(p.getMethod());
            }
        }
        List<DailyRow> rows = new ArrayList<>();
        for (Appointment a : all) {
            String via = String.join(", ", methods.getOrDefault(a.getId(), Set.of()));
            rows.add(new DailyRow(a.getStartAt().atZone(zone()).toLocalTime().toString(), a.getReferenceNumber(), a.getCustomer().getFullName(),
                    a.getCustomer().getPhone(), a.getService().getName(), a.getStaff().getFullName(), a.getStatus().name(), a.getPriceSnapshot(),
                    perAppointment.getOrDefault(a.getId(), BigDecimal.ZERO), via.isEmpty() ? null : via, a.getPaymentStatus().name()));
        }
        List<PaymentRow> pays = paid.stream().map(this::row).toList();
        PosOverlay.StatusCounts hist = pos.between(date, date);   // appointments imported from the POS on the same day
        List<PosOverlay.PosPayment> posPaid = pos.payments(date, date);
        List<PaymentRow> allPays = new ArrayList<>(pays);
        posPaid.forEach(p -> allPays.add(posRow(p)));
        allPays.sort(Comparator.comparing(PaymentRow::recordedAt));
        rows.addAll(pos.dailyRows(date));
        rows.sort(Comparator.comparing(DailyRow::time));
        return new DailyReport(date, all.stream().filter(AnalyticsServiceImpl::counts).count() + hist.bookings(),
                count(all, AppointmentStatus.COMPLETED) + hist.completed(), count(all, AppointmentStatus.CANCELLED) + hist.cancelled(),
                count(all, AppointmentStatus.NO_SHOW), sum(paid).add(sumPos(posPaid)), mergeMethods(methodStats(paid), posPaid),
                mergeServices(serviceStats(all, paid), pos.byService(date, date), posPaid), rows, allPays);
    }
}
