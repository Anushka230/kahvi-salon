package com.kahvi.salon.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Read-only reporting shapes for the merchant dashboard. Revenue = payments actually recorded (never estimated from prices). */
public final class AnalyticsDto {
    private AnalyticsDto() { }

    public record Kpis(long bookings, long completed, long cancelled, long noShow, BigDecimal revenue, BigDecimal averageSale, long payments,
                       long uniqueCustomers, long newCustomers, long returningCustomers) { }

    /** One recorded payment (money actually collected). */
    public record PaymentRow(java.time.OffsetDateTime recordedAt, String reference, String customerName, String phone, String service, String staff,
                             String method, BigDecimal amount) { }

    public record DayPoint(LocalDate date, long bookings, BigDecimal revenue) { }

    public record HourPoint(int hour, long bookings, BigDecimal revenue) { }

    public record WeekdayPoint(int dayOfWeek, String name, long bookings, BigDecimal revenue) { }

    public record ServiceStat(String name, String category, long bookings, BigDecimal revenue) { }

    public record StaffStat(String name, long bookings, long completed, long cancelled, BigDecimal revenue) { }

    public record MethodStat(String method, long payments, BigDecimal amount) { }

    public record CustomerStat(String name, String phone, String email, long bookings, BigDecimal spent) { }

    public record Overview(LocalDate from, LocalDate to, Kpis kpis, List<DayPoint> byDay, List<HourPoint> byHour,
                           List<WeekdayPoint> byWeekday, List<ServiceStat> services, List<StaffStat> staff,
                           List<MethodStat> paymentMethods, List<CustomerStat> topCustomers,
                           Integer peakHour, String peakWeekday, List<PaymentRow> payments) { }

    public record CalendarDay(LocalDate date, long total, long pending, long confirmed, long completed, long cancelled, long noShow) { }

    public record CalendarMonth(String month, List<CalendarDay> days) { }

    public record DailyRow(String time, String reference, String customerName, String phone, String service, String staff,
                           String status, BigDecimal price, BigDecimal paid, String paymentMethod, String paymentStatus) { }

    public record DailyReport(LocalDate date, long total, long completed, long cancelled, long noShow, BigDecimal revenue,
                              List<MethodStat> paymentMethods, List<ServiceStat> services, List<DailyRow> rows, List<PaymentRow> payments) { }
}
