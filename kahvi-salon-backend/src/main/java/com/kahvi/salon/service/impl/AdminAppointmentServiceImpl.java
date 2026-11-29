package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.*;
import com.kahvi.salon.service.AdminAppointmentService;
import com.kahvi.salon.service.AvailabilityService;
import com.kahvi.salon.service.SettingsService;
import com.kahvi.salon.sms.AppointmentNotificationEvent;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class AdminAppointmentServiceImpl implements AdminAppointmentService {

    private final AppointmentRepository appointments;
    private final PaymentRepository payments;
    private final StaffRepository staffRepo;
    private final AvailabilityService availability;
    private final SettingsService settings;
    private final AppointmentMapper mapper;
    private final ApplicationEventPublisher events;
    private final SalonProperties props;
    private final Clock clock;

    public AdminAppointmentServiceImpl(AppointmentRepository appointments, PaymentRepository payments, StaffRepository staffRepo,
                                       AvailabilityService availability, SettingsService settings, AppointmentMapper mapper,
                                       ApplicationEventPublisher events, SalonProperties props, Clock clock) {
        this.appointments = appointments;
        this.payments = payments;
        this.staffRepo = staffRepo;
        this.availability = availability;
        this.settings = settings;
        this.mapper = mapper;
        this.events = events;
        this.props = props;
        this.clock = clock;
    }

    private AdminAppointmentResponse view(Appointment a) {
        String paidVia = payments.findFirstByAppointmentIdAndRefundedAtIsNullOrderByRecordedAtDesc(a.getId()).map(Payment::getMethod).orElse(null);
        return mapper.toAdmin(a, payments.sumForAppointment(a.getId()), paidVia);
    }

    private Appointment find(UUID id) {
        return appointments.findById(id).orElseThrow(() -> new NotFoundException("Appointment not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminAppointmentResponse> search(String q, LocalDate from, LocalDate to, UUID serviceId, UUID staffId,
                                                         AppointmentStatus status, int page, int size) {
        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String term = "%" + q.trim().toLowerCase().replace("%", "").replace("_", "") + "%";
                String digits = q.replaceAll("\\D", "");
                var customer = root.join("customer");
                List<Predicate> any = new ArrayList<>();
                any.add(cb.like(cb.lower(customer.get("fullName")), term));
                any.add(cb.like(cb.lower(root.get("referenceNumber")), term));
                if (!digits.isEmpty() && q.trim().matches("[0-9 ()+.-]+")) any.add(cb.like(customer.get("phone"), "%" + digits + "%"));   // only when the text looks like a phone number (a reference such as KH-AB2C must not match phones containing "2")
                p.add(cb.or(any.toArray(new Predicate[0])));
            }
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("startAt"), from.atStartOfDay(props.timezone()).toInstant()));
            if (to != null) p.add(cb.lessThan(root.get("startAt"), to.plusDays(1).atStartOfDay(props.timezone()).toInstant()));
            if (serviceId != null) p.add(cb.equal(root.get("service").get("id"), serviceId));
            if (staffId != null) p.add(cb.equal(root.get("staff").get("id"), staffId));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            return cb.and(p.toArray(new Predicate[0]));
        };
        int safeSize = Math.min(Math.max(size, 1), 100);
        var result = appointments.findAll(spec, PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "startAt")));
        return PageResponse.of(result.map(this::view));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminAppointmentResponse get(UUID id) {
        return view(find(id));
    }

    @Override
    public AdminAppointmentResponse confirm(UUID id) {
        Appointment a = find(id);
        require(a, "confirm", AppointmentStatus.PENDING);
        a.setStatus(AppointmentStatus.CONFIRMED);
        appointments.save(a);
        events.publishEvent(new AppointmentNotificationEvent(a.getId(), SmsMessageType.CONFIRMED));
        return view(a);
    }

    @Override
    public AdminAppointmentResponse reschedule(UUID id, RescheduleRequest req) {
        Appointment a = find(id);
        require(a, "reschedule", AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        Instant start = req.startsAt().toInstant();
        String problem = availability.dateProblem(start.atZone(props.timezone()).toLocalDate());
        if (problem != null) throw new BusinessRuleException(problem);

        UUID staffId = req.staffId() != null ? req.staffId() : a.getStaff().getId();
        Staff staff = staffRepo.lockById(staffId).filter(Staff::isActive).orElseThrow(() -> new NotFoundException("Specialist not found"));
        if (!availability.isStartAvailable(staff, a.getService(), start, a.getId())) {
            throw new com.kahvi.salon.exception.ConflictException("That time is not available for this specialist.");
        }
        int buffer = settings.getBookingSettings().bufferMinutes();
        a.setStaff(staff);
        a.setStartAt(start);
        a.setEndAt(start.plus(Duration.ofMinutes(a.getDurationMinutes())));
        a.setBlockedUntil(a.getEndAt().plus(Duration.ofMinutes(buffer)));
        appointments.saveAndFlush(a);
        events.publishEvent(new AppointmentNotificationEvent(a.getId(), SmsMessageType.RESCHEDULED));
        return view(a);
    }

    @Override
    public AdminAppointmentResponse cancel(UUID id, String reason) {
        Appointment a = find(id);
        require(a, "cancel", AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        a.setStatus(AppointmentStatus.CANCELLED);
        a.setCancelledAt(clock.instant());
        a.setCancelReason(reason);
        a.setCancelledBy(CancelledBy.ADMIN);
        if (a.getPaymentStatus() == PaymentStatus.PAID) a.setPaymentStatus(PaymentStatus.REFUND_DUE);
        appointments.save(a);
        events.publishEvent(new AppointmentNotificationEvent(a.getId(), SmsMessageType.CANCELLED));
        return view(a);
    }

    @Override
    public AdminAppointmentResponse complete(UUID id, CompleteRequest req, String actor) {
        Appointment a = find(id);
        require(a, "complete", AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        a.setStatus(AppointmentStatus.COMPLETED);
        // Revenue counts only payments that were actually collected. Online payments are already recorded; in-salon ones are entered here.
        if (a.getPaymentStatus() != PaymentStatus.PAID && req != null && req.amountPaid() != null && req.amountPaid().compareTo(BigDecimal.ZERO) > 0) {
            Payment p = new Payment();
            p.setAppointment(a);
            p.setAmount(req.amountPaid());
            p.setMethod(req.method() == null || req.method().isBlank() ? "CASH" : req.method());
            p.setRecordedBy(actor);
            payments.save(p);
            a.setPaymentStatus(PaymentStatus.PAID);
        }
        appointments.save(a);
        return view(a);
    }

    @Override
    public AdminAppointmentResponse markRefunded(UUID id) {
        Appointment a = find(id);
        if (a.getPaymentStatus() != PaymentStatus.REFUND_DUE) throw new BusinessRuleException("No refund is due on this appointment");
        Instant now = clock.instant();
        payments.findByAppointmentId(a.getId()).forEach(p -> { if (p.getRefundedAt() == null) p.setRefundedAt(now); });
        a.setPaymentStatus(PaymentStatus.REFUNDED);
        appointments.save(a);
        return view(a);
    }

    @Override
    public AdminAppointmentResponse noShow(UUID id) {
        Appointment a = find(id);
        require(a, "mark as no-show", AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);
        a.setStatus(AppointmentStatus.NO_SHOW);
        appointments.save(a);
        return view(a);
    }

    private static void require(Appointment a, String action, AppointmentStatus... allowed) {
        if (!Set.of(allowed).contains(a.getStatus())) {
            throw new BusinessRuleException("Cannot " + action + " an appointment that is " + a.getStatus());
        }
    }
}
