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
@RequestMapping("/api/admin/dashboard")
@Tag(name = "Admin: dashboard")
public class AdminDashboardController {

    private final DashboardService dashboard;
    private final AnalyticsService analytics;

    public AdminDashboardController(DashboardService dashboard, AnalyticsService analytics) {
        this.dashboard = dashboard;
        this.analytics = analytics;
    }


    @GetMapping("/summary")
    public DashboardSummary summary() { return dashboard.summary(); }

    @GetMapping("/analytics")
    @Operation(summary = "Sales, bookings, services, customers and specialists for a period (default: last 30 days)")
    public AnalyticsDto.Overview analytics(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analytics.overview(from, to);
    }

    @GetMapping("/calendar")
    @Operation(summary = "Bookings per day for a month (yyyy-MM)")
    public AnalyticsDto.CalendarMonth calendar(@RequestParam java.time.YearMonth month) { return analytics.calendar(month); }

    @GetMapping("/daily")
    @Operation(summary = "Daily report: every booking of one day plus totals")
    public AnalyticsDto.DailyReport daily(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return analytics.daily(date);
    }
}
