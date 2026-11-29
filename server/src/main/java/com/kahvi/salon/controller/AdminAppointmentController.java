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
@RequestMapping("/api/admin/appointments")
@Tag(name = "Admin: appointments")
public class AdminAppointmentController {

    private final AdminAppointmentService admin;

    public AdminAppointmentController(AdminAppointmentService admin) {
        this.admin = admin;
    }


    @GetMapping
    @Operation(summary = "Paged, filterable list (q matches name, mobile number or reference)")
    public PageResponse<AdminAppointmentResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) UUID staffId,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return admin.search(q, from, to, serviceId, staffId, status, page, size);
    }

    @GetMapping("/{id}")
    public AdminAppointmentResponse get(@PathVariable UUID id) { return admin.get(id); }

    @PutMapping("/{id}/confirm")
    public AdminAppointmentResponse confirm(@PathVariable UUID id) { return admin.confirm(id); }

    @PutMapping("/{id}/reschedule")
    public AdminAppointmentResponse reschedule(@PathVariable UUID id, @Valid @RequestBody RescheduleRequest request) {
        return admin.reschedule(id, request);
    }

    @PutMapping("/{id}/cancel")
    public AdminAppointmentResponse cancel(@PathVariable UUID id, @Valid @RequestBody(required = false) CancelRequest request) {
        return admin.cancel(id, request == null ? null : request.reason());
    }

    @PutMapping("/{id}/complete")
    @Operation(summary = "Mark completed; optionally record the amount actually paid (this is what revenue is based on)")
    public AdminAppointmentResponse complete(@PathVariable UUID id, @Valid @RequestBody(required = false) CompleteRequest request,
                                             Authentication authentication) {
        return admin.complete(id, request, authentication.getName());
    }

    @PutMapping("/{id}/mark-refunded")
    @Operation(summary = "After refunding the customer in Stripe, record it here (the payment stops counting as revenue)")
    public AdminAppointmentResponse markRefunded(@PathVariable UUID id) { return admin.markRefunded(id); }

    @PutMapping("/{id}/no-show")
    public AdminAppointmentResponse noShow(@PathVariable UUID id) { return admin.noShow(id); }
}
