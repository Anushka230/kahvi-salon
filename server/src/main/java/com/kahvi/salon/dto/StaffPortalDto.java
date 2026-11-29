package com.kahvi.salon.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class StaffPortalDto {
    private StaffPortalDto() { }

    /** linked = false when this login is not connected to a specialist yet (the owner links it). */
    public record Me(String fullName, String specialization, String photoUrl, boolean linked) { }

    public record Summary(long todayBookings, long upcomingBookings, long monthBookings, long monthCompleted, BigDecimal monthEarnings, BigDecimal todayEarnings) { }

    public record Day(LocalDate date, long total, long completed, BigDecimal earnings, List<AnalyticsDto.DailyRow> rows) { }
}
