package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AvailabilityResponse;
import com.kahvi.salon.dto.BookingSettingsDto;
import com.kahvi.salon.dto.SlotResponse;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.repository.*;
import com.kahvi.salon.service.AvailabilityService;
import com.kahvi.salon.service.SettingsService;
import com.kahvi.salon.service.SlotCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class AvailabilityServiceImpl implements AvailabilityService {

    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private final SalonServiceRepository services;
    private final StaffRepository staffRepo;
    private final BusinessHoursRepository hoursRepo;
    private final HolidayRepository holidays;
    private final AppointmentRepository appointments;
    private final SettingsService settings;
    private final SalonProperties props;
    private final Clock clock;

    public AvailabilityServiceImpl(SalonServiceRepository services, StaffRepository staffRepo, BusinessHoursRepository hoursRepo,
                                   HolidayRepository holidays, AppointmentRepository appointments, SettingsService settings,
                                   SalonProperties props, Clock clock) {
        this.services = services;
        this.staffRepo = staffRepo;
        this.hoursRepo = hoursRepo;
        this.holidays = holidays;
        this.appointments = appointments;
        this.settings = settings;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public AvailabilityResponse getAvailability(UUID serviceId, UUID staffId, LocalDate date) {
        SalonService service = services.findById(serviceId).filter(SalonService::isActive)
                .orElseThrow(() -> new NotFoundException("Service not found"));
        String problem = dateProblem(date);
        if (problem != null) return new AvailabilityResponse(date, false, problem, List.of());

        List<Staff> candidates;
        if (staffId != null) {
            candidates = List.of(staffRepo.findById(staffId).filter(Staff::isActive)
                    .orElseThrow(() -> new NotFoundException("Specialist not found")));
        } else {
            candidates = staffRepo.findByActiveTrueOrderByFullNameAsc();
        }
        TreeSet<Instant> starts = new TreeSet<>();
        TreeSet<Instant> all = new TreeSet<>();   // same rules but ignoring existing bookings: the difference is "busy"
        for (Staff s : candidates) {
            starts.addAll(startsFor(s, service, date, null, false));
            all.addAll(startsFor(s, service, date, null, true));
        }
        all.removeAll(starts);

        List<SlotResponse> slots = starts.stream().map(this::slot).toList();
        List<SlotResponse> busy = all.stream().map(this::slot).toList();
        String message = slots.isEmpty() ? (busy.isEmpty() ? "No times are available on this day." : "Every time on this day is already booked. Please pick another day.") : null;
        return new AvailabilityResponse(date, true, message, slots, busy);
    }

    private SlotResponse slot(Instant i) {
        return new SlotResponse(i.atZone(props.timezone()).toOffsetDateTime(), LABEL.format(i.atZone(props.timezone())));
    }

    @Override
    public String dateProblem(LocalDate date) {
        LocalDate today = LocalDate.now(clock.withZone(props.timezone()));
        BookingSettingsDto rules = settings.getBookingSettings();
        if (date.isBefore(today)) return "That date is in the past.";
        if (date.isAfter(today.plusDays(rules.maxAdvanceDays()))) {
            return "Bookings can be made up to " + rules.maxAdvanceDays() + " days in advance.";
        }
        if (holidays.existsByDate(date)) return "The salon is closed on this day (holiday).";
        BusinessHours hours = hoursRepo.findByDayOfWeek(date.getDayOfWeek().getValue()).orElse(null);
        if (hours == null || hours.isClosed()) return "The salon is closed on this day.";
        return null;
    }

    @Override
    public boolean isStartAvailable(Staff staff, SalonService service, Instant start, UUID ignoredAppointmentId) {
        LocalDate date = start.atZone(props.timezone()).toLocalDate();
        return startsFor(staff, service, date, ignoredAppointmentId, false).contains(start);
    }

    /** All valid start instants for one specialist/service/date, reading live data. Assumes the date itself is bookable. */
    private List<Instant> startsFor(Staff staff, SalonService service, LocalDate date, UUID ignoredAppointmentId, boolean ignoreBookings) {
        int dow = date.getDayOfWeek().getValue();
        BusinessHours hours = hoursRepo.findByDayOfWeek(dow).orElse(null);
        if (hours == null || hours.isClosed() || hours.getOpenTime() == null) return List.of();
        StaffAvailability avail = staff.getAvailability().stream().filter(a -> a.getDayOfWeek() == dow).findFirst().orElse(null);
        if (avail == null) return List.of();   // specialist does not work this weekday

        LocalTime winStart = max(hours.getOpenTime(), avail.getStartTime());
        LocalTime winEnd = min(hours.getCloseTime(), avail.getEndTime());

        List<SlotCalculator.TimeRange> breaks = staff.getBreaks().stream().filter(b -> b.getDayOfWeek() == dow)
                .map(b -> new SlotCalculator.TimeRange(b.getStartTime(), b.getEndTime())).toList();

        Instant dayStart = date.atStartOfDay(props.timezone()).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(props.timezone()).toInstant();
        List<SlotCalculator.Busy> busy = ignoreBookings ? List.<SlotCalculator.Busy>of()
                : appointments.findActiveOverlapping(staff.getId(), dayStart, dayEnd).stream()
                .filter(a -> ignoredAppointmentId == null || !a.getId().equals(ignoredAppointmentId))
                .map(a -> new SlotCalculator.Busy(a.getStartAt(), a.getBlockedUntil())).toList();

        BookingSettingsDto rules = settings.getBookingSettings();
        Instant earliest = clock.instant().plus(Duration.ofHours(rules.minNoticeHours()));

        return SlotCalculator.compute(new SlotCalculator.Params(date, props.timezone(), winStart, winEnd, breaks, busy,
                service.getDurationMinutes(), rules.bufferMinutes(), rules.slotIntervalMinutes(), earliest));
    }

    private static LocalTime max(LocalTime a, LocalTime b) { return a.isAfter(b) ? a : b; }
    private static LocalTime min(LocalTime a, LocalTime b) { return a.isBefore(b) ? a : b; }
}
