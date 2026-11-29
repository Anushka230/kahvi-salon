package com.kahvi.salon.controller;

import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.entity.User;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/me")
@Tag(name = "Customer account")
public class MeController {

    private final UserRepository users;
    private final AppointmentRepository appointments;
    private final AppointmentMapper mapper;

    private final com.kahvi.salon.repository.CustomerNotificationRepository notifications;

    public MeController(UserRepository users, AppointmentRepository appointments, AppointmentMapper mapper,
                        com.kahvi.salon.repository.CustomerNotificationRepository notifications) {
        this.notifications = notifications;
        this.users = users;
        this.appointments = appointments;
        this.mapper = mapper;
    }

    public record PhoneBody(@jakarta.validation.constraints.NotBlank @com.kahvi.salon.validation.ValidPhone String phone) { }

    /** Lets an account (e.g. a Google sign-up) add the mobile number used on its bookings. */
    @org.springframework.web.bind.annotation.PutMapping("/phone")
    @Transactional
    @Operation(summary = "Set my mobile number")
    public com.kahvi.salon.dto.UserResponse setPhone(Authentication auth, @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody PhoneBody body) {
        User u = users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new BadCredentialsException("Unknown user"));
        u.setPhone(com.kahvi.salon.validation.PhoneNumbers.normalize(body.phone()));
        users.save(u);
        return new com.kahvi.salon.dto.UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getPhone());
    }

    public record NotificationView(String type, String message, String referenceNumber, java.time.Instant createdAt) { }

    /** Booking received / confirmed / changed / cancelled / reminder messages for this customer's bookings. */
    @GetMapping("/notifications")
    @Transactional(readOnly = true)
    @Operation(summary = "My notifications")
    public List<NotificationView> notifications(Authentication auth) {
        User u = users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new BadCredentialsException("Unknown user"));
        if (u.getPhone() == null) return List.of();
        return notifications.forCustomer(u.getEmail(), u.getPhone(), org.springframework.data.domain.PageRequest.of(0, 30)).stream()
                .map(n -> new NotificationView(n.getType(), n.getMessage(), n.getAppointment().getReferenceNumber(), n.getCreatedAt())).toList();
    }

    /** Bookings made with the same email AND phone number as this account (no one can see bookings by email alone). */
    @GetMapping("/appointments")
    @Transactional(readOnly = true)
    @Operation(summary = "My appointments")
    public List<AppointmentResponse> mine(Authentication auth) {
        User u = users.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new BadCredentialsException("Unknown user"));
        if (u.getPhone() == null) return List.of();
        return appointments.findByCustomerEmailIgnoreCaseAndCustomerPhoneOrderByStartAtDesc(u.getEmail(), u.getPhone())
                .stream().map(mapper::toPublic).toList();
    }
}
