package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.*;
import com.kahvi.salon.service.AppointmentService;
import com.kahvi.salon.service.AvailabilityService;
import com.kahvi.salon.service.SettingsService;
import com.kahvi.salon.sms.AppointmentNotificationEvent;
import com.kahvi.salon.validation.PhoneNumbers;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class AppointmentServiceImpl implements AppointmentService {

    private static final String REF_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";   // no 0/O/1/I/L
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppointmentRepository appointments;
    private final SalonServiceRepository services;
    private final StaffRepository staffRepo;
    private final CustomerRepository customers;
    private final AvailabilityService availability;
    private final SettingsService settings;
    private final AppointmentMapper mapper;
    private final ApplicationEventPublisher events;
    private final SalonProperties props;
    private final Clock clock;

    public AppointmentServiceImpl(AppointmentRepository appointments, SalonServiceRepository services, StaffRepository staffRepo,
                                  CustomerRepository customers, AvailabilityService availability, SettingsService settings,
                                  AppointmentMapper mapper, ApplicationEventPublisher events, SalonProperties props, Clock clock) {
        this.appointments = appointments;
        this.services = services;
        this.staffRepo = staffRepo;
        this.customers = customers;
        this.availability = availability;
        this.settings = settings;
        this.mapper = mapper;
        this.events = events;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public AppointmentResponse book(BookingRequest req) {
        // Authoritative values come from the database, never from the request.
        SalonService service = services.findById(req.serviceId()).filter(SalonService::isActive)
                .orElseThrow(() -> new NotFoundException("Service not found"));

        Instant start = req.startsAt().toInstant();
        String problem = availability.dateProblem(start.atZone(props.timezone()).toLocalDate());
        if (problem != null) throw new BusinessRuleException(problem);

        Staff chosen = reserveStylist(req.staffId(), service, start, null);

        Customer customer = upsertCustomer(req);
        int buffer = settings.getBookingSettings().bufferMinutes();

        Appointment a = new Appointment();
        a.setReferenceNumber(newReference());
        a.setCustomer(customer);
        a.setService(service);
        a.setStaff(chosen);
        a.setStartAt(start);
        a.setEndAt(start.plus(Duration.ofMinutes(service.getDurationMinutes())));
        a.setBlockedUntil(a.getEndAt().plus(Duration.ofMinutes(buffer)));
        a.setStatus(AppointmentStatus.PENDING);
        a.setPriceSnapshot(service.getPrice());
        a.setDurationMinutes(service.getDurationMinutes());
        a.setSpecialRequests(req.specialRequests() == null || req.specialRequests().isBlank() ? null : req.specialRequests().trim());
        a.setSmsConsent(req.smsConsent());
        try {
            a = appointments.saveAndFlush(a);   // DB exclusion constraint is the last line of defence
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("appointments_no_overlap")) {
                throw new ConflictException("That time slot has just been taken. Please choose another.");
            }
            throw e;
        }
        events.publishEvent(new AppointmentNotificationEvent(a.getId(), SmsMessageType.BOOKED));
        return mapper.toPublic(a);
    }

    /**
     * Locks the candidate stylist row(s) (SELECT ... FOR UPDATE) so concurrent bookings for the same stylist are serialised,
     * then re-validates the exact slot against live data. Candidates are always locked in the same order to avoid deadlocks.
     */
    Staff reserveStylist(java.util.UUID staffId, SalonService service, Instant start, java.util.UUID ignoreAppointmentId) {
        List<Staff> candidates = new ArrayList<>();
        if (staffId != null) {
            Staff s = staffRepo.findById(staffId).filter(Staff::isActive)
                    .orElseThrow(() -> new NotFoundException("Stylist not found"));
            candidates.add(s);
        } else {
            candidates.addAll(staffRepo.findByActiveTrueOrderByFullNameAsc());
        }
        for (Staff candidate : candidates) {
            Staff locked = staffRepo.lockById(candidate.getId()).orElseThrow(() -> new NotFoundException("Stylist not found"));
            if (availability.isStartAvailable(locked, service, start, ignoreAppointmentId)) return locked;
        }
        throw new ConflictException("That time is no longer available. Please choose another time.");
    }

    private Customer upsertCustomer(BookingRequest req) {
        String phone = PhoneNumbers.normalize(req.phone());
        Customer c = customers.findByPhone(phone).orElseGet(Customer::new);
        c.setPhone(phone);
        c.setFullName(req.fullName().trim());
        c.setEmail(req.email().trim());
        if (req.smsConsent() && !c.isSmsConsent()) c.setSmsConsentAt(clock.instant());
        c.setSmsConsent(req.smsConsent());
        return customers.save(c);
    }

    private String newReference() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("KH-");
            for (int i = 0; i < 8; i++) sb.append(REF_ALPHABET.charAt(RANDOM.nextInt(REF_ALPHABET.length())));
            if (!appointments.existsByReferenceNumber(sb.toString())) return sb.toString();
        }
        throw new IllegalStateException("Could not generate a unique reference number");
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentResponse lookup(String referenceNumber, String phone) {
        return mapper.toPublic(findOwned(referenceNumber, phone));
    }

    private Appointment findOwned(String referenceNumber, String phone) {
        String normalized = PhoneNumbers.normalize(phone);
        Appointment a = normalized == null ? null
                : appointments.findByReferenceNumber(referenceNumber.trim().toUpperCase()).orElse(null);
        if (a == null || !a.getCustomer().getPhone().equals(normalized)) {
            throw new NotFoundException("Appointment not found. Check the reference number and phone number.");
        }
        return a;
    }

    @Override
    public AppointmentResponse cancelByCustomer(String referenceNumber, PublicCancelRequest req) {
        Appointment a = findOwned(referenceNumber, req.phone());
        if (!a.getStatus().isActive()) throw new BusinessRuleException("This appointment can no longer be cancelled.");
        int minHours = settings.getBookingSettings().cancellationMinHoursBefore();
        if (clock.instant().isAfter(a.getStartAt().minus(Duration.ofHours(minHours)))) {
            throw new BusinessRuleException("Appointments can be cancelled online at least " + minHours
                    + " hours in advance. Please call the salon.");
        }
        a.setStatus(AppointmentStatus.CANCELLED);
        a.setCancelledAt(clock.instant());
        a.setCancelReason(req.reason());
        appointments.save(a);
        events.publishEvent(new AppointmentNotificationEvent(a.getId(), SmsMessageType.CANCELLED));
        return mapper.toPublic(a);
    }
}
