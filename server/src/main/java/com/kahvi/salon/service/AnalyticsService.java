package com.kahvi.salon.service;

import com.kahvi.salon.dto.AnalyticsDto;

import java.time.LocalDate;
import java.time.YearMonth;

public interface AnalyticsService {
    AnalyticsDto.Overview overview(LocalDate from, LocalDate to);
    AnalyticsDto.CalendarMonth calendar(YearMonth month);
    AnalyticsDto.DailyReport daily(LocalDate date);
}
