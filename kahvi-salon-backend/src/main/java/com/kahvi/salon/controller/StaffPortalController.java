package com.kahvi.salon.controller;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AnalyticsDto;
import com.kahvi.salon.dto.StaffPortalDto;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.PaymentRepository;
import com.kahvi.salon.repository.StaffRepository;
import com.kahvi.salon.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/** What a STAFF login sees: only the appointments and earnings of the specialist it is linked to. */
@RestController
@RequestMapping("/api/staff-portal")
@Tag(name = "Staff portal")
@Transactional(readOnly = true)
public class StaffPortalController {

    private final UserRepository users;
    private final StaffRepository staffRepo;
    private final AppointmentRepository appointments;
    private final PaymentRepository payments;
    private final SalonProperties props;
    private final Clock clock;

    public StaffPortalController(UserRepository users, StaffRepository staffRepo, AppointmentRepository appointments,
                                 PaymentRepository payments, SalonProperties props, Clock clock) {
        this.users = users;
        this.staffRepo = staffRepo;
        this.appointments = appointments;
        this.payments = payments;
        this.props = props;
        this.clock = clock;
    }

    private UUID staffId(Authentication auth) {
        User u = users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new BadCredentialsException("Unknown user"));
        return u.getStaffId();
    }

    private ZoneId zone() { return props.timezone(); }

    @GetMapping("/me")
    @Operation(summary = "The specialist this staff login is linked to")
    public StaffPortalDto.Me me(Authentication auth) {
        UUID id = staffId(auth);
        Staff s = id == null ? null : staffRepo.findById(id).orElse(null);
        return s == null ? new StaffPortalDto.Me(users.findByEmailIgnoreCase(auth.getName()).map(User::getFullName).orElse("Staff"), null, null, false)
                : new StaffPortalDto.Me(s.getFullName(), s.getSpecialization(), s.getPhotoUrl(), true);
    }

    private Map<UUID, BigDecimal> paid(List<Appointment> list) {
        if (list.isEmpty()) return Map.of();
        return payments.activeForAppointments(list.stream().map(Appointment::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getAppointment().getId(), Collectors.reducing(BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)));
    }

    private List<Appointment> range(UUID staffId, LocalDate from, LocalDate toInclusive) {
        if (staffId == null) return List.of();
        return appointments.findByStaffIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(
                staffId, from.atStartOfDay(zone()).toInstant(), toInclusive.plusDays(1).atStartOfDay(zone()).toInstant());
    }

    @GetMapping("/summary")
    @Operation(summary = "My bookings and earnings (today, upcoming, this month)")
    public StaffPortalDto.Summary summary(Authentication auth) {
        UUID id = staffId(auth);
        LocalDate today = LocalDate.now(clock.withZone(zone()));
        List<Appointment> month = range(id, today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
        Map<UUID, BigDecimal> paid = paid(month);
        Instant now = clock.instant();
        long todayCount = month.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED && a.getStartAt().atZone(zone()).toLocalDate().equals(today)).count();
        BigDecimal todayEarn = month.stream().filter(a -> a.getStartAt().atZone(zone()).toLocalDate().equals(today)).map(a -> paid.getOrDefault(a.getId(), BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
        long upcoming = id == null ? 0 : appointments.findByStaffIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(id, now, now.plus(Duration.ofDays(60)))
                .stream().filter(a -> a.getStatus().isActive()).count();
        return new StaffPortalDto.Summary(todayCount, upcoming, month.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED).count(),
                month.stream().filter(a -> a.getStatus() == AppointmentStatus.COMPLETED).count(),
                month.stream().map(a -> paid.getOrDefault(a.getId(), BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add), todayEarn);
    }

    @GetMapping("/day")
    @Operation(summary = "My appointments for one day")
    public StaffPortalDto.Day day(Authentication auth, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate d = date != null ? date : LocalDate.now(clock.withZone(zone()));
        List<Appointment> list = range(staffId(auth), d, d);
        Map<UUID, BigDecimal> paid = paid(list);
        List<AnalyticsDto.DailyRow> rows = list.stream().map(a -> new AnalyticsDto.DailyRow(
                a.getStartAt().atZone(zone()).toLocalTime().toString(), a.getReferenceNumber(), a.getCustomer().getFullName(), a.getCustomer().getPhone(),
                a.getService().getName(), a.getStaff().getFullName(), a.getStatus().name(), a.getPriceSnapshot(), paid.getOrDefault(a.getId(), BigDecimal.ZERO),
                null, a.getPaymentStatus().name())).toList();
        return new StaffPortalDto.Day(d, list.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED).count(),
                list.stream().filter(a -> a.getStatus() == AppointmentStatus.COMPLETED).count(),
                rows.stream().map(AnalyticsDto.DailyRow::paid).reduce(BigDecimal.ZERO, BigDecimal::add), rows);
    }
}
