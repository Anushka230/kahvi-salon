package com.kahvi.salon.controller;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/appointments")
@Tag(name = "Booking")
public class AppointmentController {

    private final AppointmentService appointments;
    private final AvailabilityService availability;
    private final PaymentService payments;

    public AppointmentController(AppointmentService appointments, AvailabilityService availability, PaymentService payments) {
        this.payments = payments;
        this.appointments = appointments;
        this.availability = availability;
    }


    @GetMapping("/availability")
    @Operation(summary = "Available start times, calculated live from hours, specialists, breaks, holidays and existing bookings")
    public AvailabilityResponse availability(@RequestParam UUID serviceId, @RequestParam(required = false) UUID staffId,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        payments.expireStaleHolds();   // slots held by abandoned online checkouts become available again
        return availability.getAvailability(serviceId, staffId, date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Book an appointment (slot is re-validated and locked server-side)")
    public AppointmentResponse book(@Valid @RequestBody BookingRequest request) { return appointments.book(request); }

    @GetMapping("/{referenceNumber}")
    @Operation(summary = "Look up one appointment; requires the reference number AND the booking phone number")
    public AppointmentResponse lookup(@PathVariable String referenceNumber, @RequestParam String phone) {
        return appointments.lookup(referenceNumber, phone);
    }

    @PostMapping("/{referenceNumber}/cancel")
    @Operation(summary = "Customer cancellation (subject to the cancellation window)")
    public AppointmentResponse cancel(@PathVariable String referenceNumber, @Valid @RequestBody PublicCancelRequest request) {
        return appointments.cancelByCustomer(referenceNumber, request);
    }
}
