package com.kahvi.salon.service;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.ContactSettingsDto;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.SmsLogRepository;
import com.kahvi.salon.service.impl.NotificationServiceImpl;
import com.kahvi.salon.sms.MockSmsService;
import com.kahvi.salon.sms.SmsResult;
import com.kahvi.salon.sms.SmsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    static final Instant NOW = Instant.parse("2027-01-10T12:00:00Z");

    @Mock AppointmentRepository appointments;
    @Mock SmsLogRepository logs;
    @Mock SettingsService settings;
    @Mock PlatformTransactionManager txManager;
    @Mock com.kahvi.salon.repository.AdminNotificationRepository adminNotifications;
    @Mock com.kahvi.salon.repository.CustomerNotificationRepository customerNotifications;
    @Mock SmsService sms;

    NotificationServiceImpl service;
    Appointment appt;

    @BeforeEach
    void setUp() {
        lenient().when(sms.providerName()).thenReturn("MOCK");
        service = new NotificationServiceImpl(appointments, logs, sms, settings,
                new SalonProperties("Kahvi", ZoneId.of("America/Chicago"), null), Clock.fixed(NOW, ZoneOffset.UTC), txManager, adminNotifications, customerNotifications);

        Customer c = new Customer();
        c.setFullName("Jane Doe");
        c.setPhone("+16305550142");
        SalonService svc = new SalonService();
        svc.setName("Balayage");
        appt = new Appointment();
        ReflectionIds.set(appt, UUID.randomUUID());
        appt.setCustomer(c);
        appt.setService(svc);
        appt.setReferenceNumber("KH-ABCDEFGH");
        appt.setStartAt(Instant.parse("2027-01-12T16:00:00Z"));   // 10:00 AM CST
        appt.setSmsConsent(true);
        lenient().when(appointments.findById(appt.getId())).thenReturn(Optional.of(appt));
        lenient().when(settings.isSmsEnabled()).thenReturn(true);
        lenient().when(settings.getContact()).thenReturn(new ContactSettingsDto("Kahvi", "addr", "+1 (630) 759-3950", ""));
        lenient().when(logs.existsByDedupeKey(any())).thenReturn(false);
    }

    @Test
    void confirmedMessageUsesTheRequiredWordingAndLocalTime() {
        when(sms.send(any(), any())).thenReturn(SmsResult.ok("SM123"));
        service.send(appt.getId(), SmsMessageType.CONFIRMED);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(sms).send(eq("+16305550142"), body.capture());
        assertThat(body.getValue()).isEqualTo(
                "Hi Jane, your appointment at Kahvi Beauty Salon is confirmed for Tuesday, January 12 at 10:00 AM. Service: Balayage. We look forward to seeing you!");
        var log = ArgumentCaptor.forClass(SmsLog.class);
        verify(logs).save(log.capture());
        assertThat(log.getValue().getStatus()).isEqualTo(SmsStatus.SENT);
        assertThat(log.getValue().getProviderReference()).isEqualTo("SM123");
        assertThat(log.getValue().getAttempts()).isEqualTo(1);
    }

    @Test
    void noConsentMeansNoSmsIsSentAndTheSkipIsLogged() {
        appt.setSmsConsent(false);
        service.send(appt.getId(), SmsMessageType.BOOKED);
        verify(sms, never()).send(any(), any());
        var log = ArgumentCaptor.forClass(SmsLog.class);
        verify(logs).save(log.capture());
        assertThat(log.getValue().getStatus()).isEqualTo(SmsStatus.SKIPPED);
    }

    @Test
    void disabledInSettingsSkips() {
        when(settings.isSmsEnabled()).thenReturn(false);
        service.send(appt.getId(), SmsMessageType.BOOKED);
        verify(sms, never()).send(any(), any());
    }

    @Test
    void duplicateMessagesAreNeverSentTwice() {
        when(logs.existsByDedupeKey(any())).thenReturn(true);
        service.send(appt.getId(), SmsMessageType.REMINDER);
        verify(sms, never()).send(any(), any());
        verify(logs, never()).save(any());
    }

    @Test
    void retryableFailureIsScheduledForRetry() {
        when(sms.send(any(), any())).thenReturn(SmsResult.failed("timeout", true));
        service.send(appt.getId(), SmsMessageType.CONFIRMED);
        var log = ArgumentCaptor.forClass(SmsLog.class);
        verify(logs).save(log.capture());
        assertThat(log.getValue().getStatus()).isEqualTo(SmsStatus.FAILED);
        assertThat(log.getValue().getErrorDetails()).contains("timeout");
        assertThat(log.getValue().getNextRetryAt()).isAfter(NOW);
    }

    @Test
    void permanentFailureIsNotRetried() {
        when(sms.send(any(), any())).thenReturn(SmsResult.failed("invalid number", false));
        service.send(appt.getId(), SmsMessageType.CONFIRMED);
        var log = ArgumentCaptor.forClass(SmsLog.class);
        verify(logs).save(log.capture());
        assertThat(log.getValue().getStatus()).isEqualTo(SmsStatus.FAILED);
        assertThat(log.getValue().getNextRetryAt()).isNull();
    }

    @Test
    void rescheduleAndReminderKeysChangeWhenTheTimeChanges() {
        String k1 = NotificationServiceImpl.dedupeKey(appt, SmsMessageType.RESCHEDULED);
        appt.setStartAt(Instant.parse("2027-01-13T16:00:00Z"));
        String k2 = NotificationServiceImpl.dedupeKey(appt, SmsMessageType.RESCHEDULED);
        assertThat(k1).isNotEqualTo(k2);
        assertThat(NotificationServiceImpl.dedupeKey(appt, SmsMessageType.CONFIRMED)).isEqualTo("CONFIRMED:" + appt.getId());
    }

    @Test
    void mockProviderRecordsInsteadOfSending() {
        MockSmsService mock = new MockSmsService();
        assertThat(mock.send("+16305550142", "hello").success()).isTrue();
        assertThat(mock.getSent()).hasSize(1);
        mock.failNextWith("boom");
        assertThat(mock.send("+16305550142", "x").retryable()).isTrue();
    }
}
