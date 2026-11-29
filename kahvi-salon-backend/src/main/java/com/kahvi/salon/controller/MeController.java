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

    public MeController(UserRepository users, AppointmentRepository appointments, AppointmentMapper mapper) {
        this.users = users;
        this.appointments = appointments;
        this.mapper = mapper;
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
