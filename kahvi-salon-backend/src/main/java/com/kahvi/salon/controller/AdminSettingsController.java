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
@RequestMapping("/api/admin/settings")
@Tag(name = "Admin: settings")
public class AdminSettingsController {

    private final SettingsService settings;

    public AdminSettingsController(SettingsService settings) {
        this.settings = settings;
    }


    @GetMapping("/business-hours")
    public BusinessHoursResponse hours() { return settings.getBusinessHours(); }

    @PutMapping("/business-hours")
    public BusinessHoursResponse updateHours(@Valid @RequestBody BusinessHoursUpdateRequest request) {
        return settings.updateBusinessHours(request);
    }

    @GetMapping("/booking")
    public BookingSettingsDto booking() { return settings.getBookingSettings(); }

    @PutMapping("/booking")
    public BookingSettingsDto updateBooking(@Valid @RequestBody BookingSettingsDto dto) { return settings.updateBookingSettings(dto); }

    @GetMapping("/contact")
    public ContactSettingsDto contact() { return settings.getContact(); }

    @PutMapping("/contact")
    public ContactSettingsDto updateContact(@Valid @RequestBody ContactSettingsDto dto) { return settings.updateContact(dto); }

    @GetMapping("/sms")
    @Operation(summary = "SMS settings and active provider (credentials are environment variables, never exposed)")
    public SmsSettingsResponse sms() { return settings.getSms(); }

    @PutMapping("/sms")
    public SmsSettingsResponse updateSms(@Valid @RequestBody SmsSettingsDto dto) { return settings.updateSms(dto); }

    @GetMapping("/notifications")
    @Operation(summary = "Where new-booking alerts are texted (the owner's own number)")
    public AdminNotifySettingsDto notifications() { return settings.getAdminNotify(); }

    @PutMapping("/notifications")
    public AdminNotifySettingsDto updateNotifications(@Valid @RequestBody AdminNotifySettingsDto dto) { return settings.updateAdminNotify(dto); }

    @GetMapping("/holidays")
    public List<HolidayResponse> holidays() { return settings.listHolidays(false); }

    @PostMapping("/holidays")
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayResponse addHoliday(@Valid @RequestBody HolidayRequest request) { return settings.addHoliday(request); }

    @PutMapping("/holidays/{id}")
    public HolidayResponse updateHoliday(@PathVariable UUID id, @Valid @RequestBody HolidayRequest request) {
        return settings.updateHoliday(id, request);
    }

    @DeleteMapping("/holidays/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteHoliday(@PathVariable UUID id) { settings.deleteHoliday(id); }
}
