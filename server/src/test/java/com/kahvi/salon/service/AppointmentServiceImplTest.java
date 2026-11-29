package com.kahvi.salon.service;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.BookingRequest;
import com.kahvi.salon.dto.BookingSettingsDto;
import com.kahvi.salon.dto.PublicCancelRequest;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.*;
import com.kahvi.salon.service.impl.AppointmentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceImplTest {

    static final Instant NOW = Instant.parse("2027-01-10T12:00:00Z");
    static final OffsetDateTime START = OffsetDateTime.parse("2027-01-12T10:00:00-06:00");

    @Mock AppointmentRepository appointments;
    @Mock SalonServiceRepository services;
    @Mock StaffRepository staffRepo;
    @Mock CustomerRepository customers;
    @Mock AvailabilityService availability;
    @Mock SettingsService settings;
    @Mock ApplicationEventPublisher events;
    @Mock com.kahvi.salon.payment.PaymentGateway gateway;
    @Mock PaymentService paymentService;

    AppointmentServiceImpl service;
    SalonService haircut;
    Staff stylist;

    @BeforeEach
    void setUp() {
        SalonProperties props = new SalonProperties("Kahvi", ZoneId.of("America/Chicago"), null);
        service = new AppointmentServiceImpl(appointments, services, staffRepo, customers, availability, settings,
                new AppointmentMapper(props), events, props, Clock.fixed(NOW, ZoneOffset.UTC), gateway, paymentService);

        haircut = new SalonService();
        ReflectionIds.set(haircut, UUID.randomUUID());
        haircut.setName("Women's Haircut");
        haircut.setPrice(new BigDecimal("55.00"));
        haircut.setDurationMinutes(60);
        haircut.setActive(true);
        stylist = new Staff();
        ReflectionIds.set(stylist, UUID.randomUUID());
        stylist.setFullName("Placeholder Stylist");
        stylist.setActive(true);

        lenient().when(services.findById(haircut.getId())).thenReturn(Optional.of(haircut));
        lenient().when(settings.getBookingSettings()).thenReturn(new BookingSettingsDto(60, 2, 10, 15, 24, ""));
    }

    private BookingRequest request(UUID staffId) {
        return new BookingRequest(haircut.getId(), staffId, START, "Jane Doe", "jane@example.com", "(630) 555-0142", "note", true, null);
    }

    @Test
    void closedHolidayOrPastDatesAreRejectedBeforeAnythingIsLocked() {
        when(availability.dateProblem(LocalDate.of(2027, 1, 12))).thenReturn("The salon is closed on this day.");
        assertThatThrownBy(() -> service.book(request(null))).isInstanceOf(BusinessRuleException.class).hasMessageContaining("closed");
        verify(staffRepo, never()).lockById(any());
        verify(appointments, never()).saveAndFlush(any());
    }

    @Test
    void unknownOrInactiveServiceIsNotFound() {
        haircut.setActive(false);
        assertThatThrownBy(() -> service.book(request(null))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void slotsThatFailRevalidationAreRejectedWithConflict() {
        stylist.setActive(true);
        when(availability.dateProblem(any())).thenReturn(null);
        when(staffRepo.findById(stylist.getId())).thenReturn(Optional.of(stylist));
        when(staffRepo.lockById(stylist.getId())).thenReturn(Optional.of(stylist));
        when(availability.isStartAvailable(eq(stylist), eq(haircut), any(), isNull())).thenReturn(false);

        assertThatThrownBy(() -> service.book(request(stylist.getId()))).isInstanceOf(ConflictException.class);
        verify(appointments, never()).saveAndFlush(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void priceDurationAndStatusComeFromTheDatabaseNotTheClient() {
        when(availability.dateProblem(any())).thenReturn(null);
        when(staffRepo.findById(stylist.getId())).thenReturn(Optional.of(stylist));
        when(staffRepo.lockById(stylist.getId())).thenReturn(Optional.of(stylist));
        when(availability.isStartAvailable(eq(stylist), eq(haircut), any(), isNull())).thenReturn(true);
        when(customers.findByPhone("+16305550142")).thenReturn(Optional.empty());
        when(customers.save(any(Customer.class))).thenAnswer(i -> i.getArgument(0));
        when(appointments.existsByReferenceNumber(any())).thenReturn(false);
        when(appointments.saveAndFlush(any(Appointment.class))).thenAnswer(i -> {
            Appointment a = i.getArgument(0);
            ReflectionIds.set(a, UUID.randomUUID());
            a.setCreatedAt(NOW);
            return a;
        });

        var response = service.book(request(stylist.getId()));

        var saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).saveAndFlush(saved.capture());
        Appointment a = saved.getValue();
        assertThat(a.getPriceSnapshot()).isEqualByComparingTo("55.00");
        assertThat(a.getDurationMinutes()).isEqualTo(60);
        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.PENDING);
        assertThat(a.getStartAt()).isEqualTo(START.toInstant());
        assertThat(a.getEndAt()).isEqualTo(START.toInstant().plusSeconds(3600));
        assertThat(a.getBlockedUntil()).isEqualTo(START.toInstant().plusSeconds(3600 + 600));   // 10 min buffer
        assertThat(a.getCustomer().getPhone()).isEqualTo("+16305550142");
        assertThat(response.referenceNumber()).matches("KH-[A-HJKMNP-Z2-9]{8}");
        assertThat(response.estimatedPrice()).isEqualByComparingTo("55.00");
        verify(staffRepo).lockById(stylist.getId());   // row lock taken before the slot is re-validated
    }

    @Test
    void anyStylistTriesCandidatesInOrderUntilOneIsFree() {
        Staff second = new Staff();
        ReflectionIds.set(second, UUID.randomUUID());
        second.setFullName("Second Stylist");
        second.setActive(true);
        when(availability.dateProblem(any())).thenReturn(null);
        when(staffRepo.findByActiveTrueOrderByFullNameAsc()).thenReturn(List.of(stylist, second));
        when(staffRepo.lockById(stylist.getId())).thenReturn(Optional.of(stylist));
        when(staffRepo.lockById(second.getId())).thenReturn(Optional.of(second));
        when(availability.isStartAvailable(eq(stylist), any(), any(), any())).thenReturn(false);
        when(availability.isStartAvailable(eq(second), any(), any(), any())).thenReturn(true);
        when(customers.save(any(Customer.class))).thenAnswer(i -> i.getArgument(0));
        when(appointments.saveAndFlush(any(Appointment.class))).thenAnswer(i -> { Appointment a = i.getArgument(0); ReflectionIds.set(a, UUID.randomUUID()); return a; });

        service.book(request(null));

        var saved = ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStaff()).isSameAs(second);
    }

    private Appointment existing(Instant start, String phone) {
        Customer c = new Customer();
        c.setFullName("Jane Doe");
        c.setPhone(phone);
        Appointment a = new Appointment();
        ReflectionIds.set(a, UUID.randomUUID());
        a.setReferenceNumber("KH-ABCDEFGH");
        a.setCustomer(c);
        a.setService(haircut);
        a.setStaff(stylist);
        a.setStartAt(start);
        a.setEndAt(start.plusSeconds(3600));
        a.setStatus(AppointmentStatus.CONFIRMED);
        return a;
    }

    @Test
    void lookupNeedsTheMatchingPhoneAndRevealsNothingOtherwise() {
        when(appointments.findByReferenceNumber("KH-ABCDEFGH")).thenReturn(Optional.of(existing(START.toInstant(), "+16305550142")));
        assertThat(service.lookup("kh-abcdefgh", "630-555-0142").customerName()).isEqualTo("Jane Doe");
        assertThatThrownBy(() -> service.lookup("KH-ABCDEFGH", "630-555-9999")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.lookup("KH-ABCDEFGH", "garbage")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void customersCannotCancelInsideTheCancellationWindow() {
        // appointment starts in 10 hours; policy needs 24
        Appointment soon = existing(NOW.plusSeconds(10 * 3600), "+16305550142");
        when(appointments.findByReferenceNumber("KH-ABCDEFGH")).thenReturn(Optional.of(soon));
        assertThatThrownBy(() -> service.cancelByCustomer("KH-ABCDEFGH", new PublicCancelRequest("6305550142", null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("24 hours");
        assertThat(soon.getStatus()).isEqualTo(AppointmentStatus.CONFIRMED);
        // ...but the salon is told about the request
        verify(events).publishEvent(argThat((Object e) -> e instanceof com.kahvi.salon.sms.AdminAlertEvent a && a.kind().equals("CANCEL_REQUEST")));
    }

    @Test
    void customersCanCancelOutsideTheWindowAndAnSmsEventIsPublished() {
        Appointment later = existing(NOW.plusSeconds(72 * 3600), "+16305550142");
        when(appointments.findByReferenceNumber("KH-ABCDEFGH")).thenReturn(Optional.of(later));
        var res = service.cancelByCustomer("KH-ABCDEFGH", new PublicCancelRequest("6305550142", "plans changed"));
        assertThat(res.status()).isEqualTo(AppointmentStatus.CANCELLED);
        verify(events, times(2)).publishEvent(any(Object.class));   // customer SMS + owner alert
    }
}
