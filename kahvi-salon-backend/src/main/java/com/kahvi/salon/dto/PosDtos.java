package com.kahvi.salon.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Read models for the imported POS history (tables pos_*). Phone numbers are masked in every list;
 * only the single-customer detail returns the full number.
 */
public final class PosDtos {
    private PosDtos() { }

    public record Stylist(long id, String name) { }

    public record Meta(LocalDate firstAppointmentDate, LocalDate lastAppointmentDate,
                       LocalDate firstCallDate, LocalDate lastCallDate,
                       long appointments, long customers, long calls, long serviceLines,
                       List<Stylist> stylists) { }

    /** One Excel import run: rows read from the file, loaded, and skipped (duplicates / placeholders / unusable rows). */
    public record ImportBatch(String id, String source, String fileName, int rowsRead, int rowsLoaded, int rowsSkipped, int rowsDuplicate, int rowsFailed,
                              String status, String via, String importedBy, String notes, java.time.OffsetDateTime importedAt) { }

    /** "servicesPerformed" counts the services on completed (Close) appointments only. */
    public record Summary(LocalDate from, LocalDate to, long totalAppointments, long totalCustomers, long servicesPerformed,
                          long completed, long cancelled, long open, long inProgress, long totalCalls) { }

    public record StylistStat(long stylistId, String stylistName, long appointments, long completed, long cancelled,
                              long servicesPerformed, long customers) { }

    public record HourStat(int hour, long appointments, long completed, long cancelled, long servicesPerformed) { }

    /** period is yyyy-MM-dd (daily) or yyyy-MM (monthly). */
    public record PeriodStat(String period, long appointments, long completed, long cancelled, long customers, long servicesPerformed) { }

    public record CustomerRow(long id, String name, String phone, long visits, long completedVisits,
                              LocalDate firstVisit, LocalDate lastVisit) { }

    public record AppointmentRow(long id, LocalDate date, LocalTime startTime, int slotCount, String status,
                                 long customerId, String customerName, String phone, String stylists, String services) { }

    public record CustomerDetail(long id, String name, String phone, long totalCalls, List<AppointmentRow> appointments) { }

    public record CallRow(LocalDateTime calledAt, String line, String phone, String callerName, boolean knownCustomer,
                          Integer totalVisits, LocalDateTime lastVisit) { }

    public record CallHour(int hour, long calls) { }

    public record CallSummary(long totalCalls, long distinctNumbers, long withoutNumber, long knownCallers, List<CallHour> byHour) { }

    public record ServiceLineRow(long id, String source, LocalTime startTime, LocalTime endTime, String serviceName, String stylistName,
                                 String customerName, String phone, boolean walkin, String status, String invoiceId,
                                 String payType, BigDecimal payAmount, BigDecimal tipAmount, LocalDateTime paidAt, LocalDateTime createdAt) { }
}
