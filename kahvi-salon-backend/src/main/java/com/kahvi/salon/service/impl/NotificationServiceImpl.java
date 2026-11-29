package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AdminNotifySettingsDto;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.repository.AdminNotificationRepository;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.CustomerNotificationRepository;
import com.kahvi.salon.repository.SmsLogRepository;
import com.kahvi.salon.service.NotificationService;
import com.kahvi.salon.service.SettingsService;
import com.kahvi.salon.sms.SmsResult;
import com.kahvi.salon.sms.SmsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);
    static final int MAX_ATTEMPTS = 3;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private final AppointmentRepository appointments;
    private final SmsLogRepository logs;
    private final AdminNotificationRepository adminNotifications;
    private final CustomerNotificationRepository customerNotifications;
    private final SmsService sms;
    private final SettingsService settings;
    private final SalonProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;

    public NotificationServiceImpl(AppointmentRepository appointments, SmsLogRepository logs, SmsService sms,
                                   SettingsService settings, SalonProperties props, Clock clock,
                                   PlatformTransactionManager txManager, AdminNotificationRepository adminNotifications,
                                   CustomerNotificationRepository customerNotifications) {
        this.adminNotifications = adminNotifications;
        this.customerNotifications = customerNotifications;
        this.appointments = appointments;
        this.logs = logs;
        this.sms = sms;
        this.settings = settings;
        this.props = props;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void send(UUID appointmentId, SmsMessageType type) {
        tx.executeWithoutResult(status -> {
            Appointment a = appointments.findById(appointmentId).orElse(null);
            if (a == null) return;
            String key = dedupeKey(a, type);
            addInApp(a, type, key);   // always shown in the customer's account, with or without SMS consent
            if (logs.existsByDedupeKey(key)) return;   // already sent / logged: never duplicate

            SmsLog entry = new SmsLog();
            entry.setAppointment(a);
            entry.setRecipient(a.getCustomer().getPhone());
            entry.setMessageType(type);
            entry.setBody(buildBody(a, type));
            entry.setDedupeKey(key);

            if (!a.isSmsConsent()) {
                skip(entry, "Customer did not consent to SMS");
            } else if (!settings.isSmsEnabled()) {
                skip(entry, "SMS notifications are disabled in settings");
            } else {
                entry.setProvider(sms.providerName());
                logs.save(entry);
                attempt(entry);
                return;
            }
            logs.save(entry);
        });
    }

    private void addInApp(Appointment a, SmsMessageType type, String key) {
        if (type == SmsMessageType.ADMIN_NEW_BOOKING || type == SmsMessageType.ADMIN_ALERT) return;
        if (customerNotifications.existsByDedupeKey(key)) return;
        CustomerNotification n = new CustomerNotification();
        n.setAppointment(a);
        n.setType(type.name());
        n.setMessage(truncate(buildBody(a, type).replace(" Reply STOP to opt out.", "")));
        n.setDedupeKey(key);
        customerNotifications.save(n);
    }

    private void skip(SmsLog entry, String reason) {
        entry.setStatus(SmsStatus.SKIPPED);
        entry.setErrorDetails(reason);
    }

    private void attempt(SmsLog entry) {
        entry.setAttempts(entry.getAttempts() + 1);
        SmsResult result = sms.send(entry.getRecipient(), entry.getBody());
        Instant now = clock.instant();
        if (result.success()) {
            entry.setStatus(SmsStatus.SENT);
            entry.setProviderReference(result.providerReference());
            entry.setSentAt(now);
            entry.setErrorDetails(null);
            entry.setNextRetryAt(null);
        } else {
            entry.setStatus(SmsStatus.FAILED);
            entry.setErrorDetails(truncate(result.error()));
            boolean again = result.retryable() && entry.getAttempts() < MAX_ATTEMPTS;
            // exponential-ish backoff: 2, 8 minutes
            entry.setNextRetryAt(again ? now.plus(Duration.ofMinutes(2L * entry.getAttempts() * entry.getAttempts())) : null);
            log.warn("SMS {} to {} failed (attempt {}): {}", entry.getMessageType(), entry.getRecipient(), entry.getAttempts(), result.error());
        }
    }

    @Override
    public void notifyAdminOfNewBooking(UUID appointmentId) {
        notifyAdmin(appointmentId, "NEW_BOOKING");
    }

    @Override
    public void notifyAdmin(UUID appointmentId, String kind) {
        tx.executeWithoutResult(status -> {
            Appointment a = appointments.findById(appointmentId).orElse(null);
            if (a == null) return;
            String key = "NEW_BOOKING".equals(kind) ? dedupeKey(a, SmsMessageType.ADMIN_NEW_BOOKING) : kind + ":" + a.getId();
            if (adminNotifications.existsByDedupeKey(key)) return;
            String message = adminMessage(a, kind);
            if (message == null) return;

            AdminNotification n = new AdminNotification();
            n.setType(kind);
            n.setMessage(message);
            n.setAppointmentId(a.getId());
            n.setReferenceNumber(a.getReferenceNumber());
            n.setDedupeKey(key);
            adminNotifications.save(n);   // the dashboard alert is always created

            AdminNotifySettingsDto cfg = settings.getAdminNotify();
            if (cfg.enabled() && cfg.phone() != null && !cfg.phone().isBlank() && settings.isSmsEnabled() && !logs.existsByDedupeKey(key)) {
                SmsLog entry = new SmsLog();
                entry.setAppointment(a);
                entry.setRecipient(cfg.phone());
                entry.setMessageType("NEW_BOOKING".equals(kind) ? SmsMessageType.ADMIN_NEW_BOOKING : SmsMessageType.ADMIN_ALERT);
                entry.setBody(message);
                entry.setDedupeKey(key);
                entry.setProvider(sms.providerName());
                logs.save(entry);
                attempt(entry);   // sent to the OWNER's own number, so customer consent does not apply
            }
        });
    }

    private String adminMessage(Appointment a, String kind) {
        String price = a.getPriceSnapshot() == null ? "?" : a.getPriceSnapshot().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
        return switch (kind) {
            case "NEW_BOOKING" -> adminSummary(a) + (a.getPaymentMethod() == PaymentMethod.ONLINE_CARD ? " Will pay online by card." : " Pays at the salon.");
            case "CUSTOMER_CANCELLED" -> "Cancelled by customer %s: %s, %s, %s.%s".formatted(a.getReferenceNumber(), a.getCustomer().getFullName(),
                    a.getService().getName(), whenText(a), a.getPaymentStatus() == PaymentStatus.REFUND_DUE ? " REFUND DUE: $" + price + " was paid online." : "");
            case "CANCEL_REQUEST" -> "Cancellation REQUESTED %s: %s wants to cancel %s (%s) but it is inside the %dh policy window. Please call %s to decide."
                    .formatted(a.getReferenceNumber(), a.getCustomer().getFullName(), a.getService().getName(), whenText(a),
                            settings.getBookingSettings().cancellationMinHoursBefore(), a.getCustomer().getPhone());
            case "PAYMENT_RECEIVED" -> "Payment received %s: $%s paid online by card by %s for %s.".formatted(a.getReferenceNumber(), price, a.getCustomer().getFullName(), a.getService().getName());
            case "REFUND_DUE" -> "REFUND DUE %s: %s paid $%s online but the booking is cancelled. Refund it in Stripe, then mark it refunded in Appointments."
                    .formatted(a.getReferenceNumber(), a.getCustomer().getFullName(), price);
            case "PAYMENT_MISMATCH" -> "Payment problem %s: an online payment did not match the booking price and was not recorded. Please check Stripe.".formatted(a.getReferenceNumber());
            default -> null;
        };
    }

    private String whenText(Appointment a) {
        ZonedDateTime local = a.getStartAt().atZone(props.timezone());
        return DateTimeFormatter.ofPattern("EEE MMM d", Locale.US).format(local) + " at " + TIME.format(local);
    }

    private String adminSummary(Appointment a) {
        ZonedDateTime local = a.getStartAt().atZone(props.timezone());
        return "New booking %s: %s, %s, %s at %s. Tel %s."
                .formatted(a.getReferenceNumber(), a.getCustomer().getFullName(), a.getService().getName(),
                        DateTimeFormatter.ofPattern("EEE MMM d", Locale.US).format(local), TIME.format(local), a.getCustomer().getPhone());
    }

    @Override
    public int sendDueReminders() {
        Instant now = clock.instant();
        int hours = settings.reminderHours();
        List<Appointment> due = appointments.findConfirmedStartingBetween(now, now.plus(Duration.ofHours(hours)));
        int count = 0;
        for (Appointment a : due) {
            // Appointments booked inside the reminder window already got a booking/confirmation message.
            if (a.getCreatedAt() != null && a.getCreatedAt().isAfter(a.getStartAt().minus(Duration.ofHours(hours)))) continue;
            try {
                send(a.getId(), SmsMessageType.REMINDER);
                count++;
            } catch (Exception e) {
                log.error("Reminder failed for appointment {}", a.getId(), e);
            }
        }
        return count;
    }

    @Override
    public int retryFailed() {
        List<SmsLog> due = logs.findRetryable(MAX_ATTEMPTS, clock.instant());
        int count = 0;
        for (SmsLog l : due) {
            try {
                tx.executeWithoutResult(status -> logs.findById(l.getId())
                        .filter(x -> x.getStatus() == SmsStatus.FAILED && x.getAttempts() < MAX_ATTEMPTS)
                        .ifPresent(this::attempt));
                count++;
            } catch (Exception e) {
                log.error("Retry failed for sms log {}", l.getId(), e);
            }
        }
        return count;
    }

    // ---- message content
    public static String dedupeKey(Appointment a, SmsMessageType type) {
        return switch (type) {
            case BOOKED, CONFIRMED, CANCELLED, ADMIN_NEW_BOOKING, ADMIN_ALERT -> type + ":" + a.getId();
            case RESCHEDULED, REMINDER -> type + ":" + a.getId() + ":" + a.getStartAt().getEpochSecond();
        };
    }

    private String buildBody(Appointment a, SmsMessageType type) {
        ZonedDateTime local = a.getStartAt().atZone(props.timezone());
        String name = a.getCustomer().getFullName().trim().split("\\s+")[0];
        String date = DATE.format(local);
        String time = TIME.format(local);
        String service = a.getService().getName();
        String phone = settings.getContact().phone();
        return switch (type) {
            case ADMIN_NEW_BOOKING, ADMIN_ALERT -> adminSummary(a);
            case BOOKED -> "Hi %s, we received your appointment request at Kahvi Beauty Salon for %s at %s. Service: %s. Reference: %s. We will confirm it shortly. Reply STOP to opt out."
                    .formatted(name, date, time, service, a.getReferenceNumber());
            case CONFIRMED -> "Hi %s, your appointment at Kahvi Beauty Salon is confirmed for %s at %s. Service: %s. We look forward to seeing you!"
                    .formatted(name, date, time, service);
            case CANCELLED -> "Hi %s, your appointment at Kahvi Beauty Salon on %s at %s (%s) has been cancelled. Call %s to book again."
                    .formatted(name, date, time, service, phone);
            case RESCHEDULED -> "Hi %s, your appointment at Kahvi Beauty Salon has been rescheduled to %s at %s. Service: %s. See you then!"
                    .formatted(name, date, time, service);
            case REMINDER -> {
                long hrs = Math.max(1, Math.round(Duration.between(clock.instant(), a.getStartAt()).toMinutes() / 60.0));
                yield "Reminder: Hi %s, your appointment at Kahvi Beauty Salon starts in about %d hour%s (%s at %s) for %s. Need to change it? Call %s."
                        .formatted(name, hrs, hrs == 1 ? "" : "s", date, time, service, phone);
            }
        };
    }

    private static String truncate(String s) {
        return s == null ? null : s.length() > 900 ? s.substring(0, 900) : s;
    }
}
