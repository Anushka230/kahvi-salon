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
@RequestMapping("/api/settings")
@Tag(name = "Public settings")
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }


    @GetMapping("/public")
    @Operation(summary = "Contact details, booking limits, timezone")
    public PublicSettingsResponse publicSettings() { return settings.getPublic(); }

    @GetMapping("/business-hours")
    @Operation(summary = "Opening hours (verified flag says whether the owner has confirmed them)")
    public BusinessHoursResponse businessHours() { return settings.getBusinessHours(); }

    @GetMapping("/holidays")
    public List<HolidayResponse> holidays() { return settings.listHolidays(true); }
}
