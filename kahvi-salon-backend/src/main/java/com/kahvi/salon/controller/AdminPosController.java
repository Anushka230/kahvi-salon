package com.kahvi.salon.controller;

import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.dto.PosDtos.*;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.service.PosReportService;
import com.kahvi.salon.service.PosReportService.Filter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Reports over the imported POS history. Everything is read-only and ADMIN-only (see SecurityConfig: /api/admin/**).
 * Date scope, in order of precedence: date (one day), month (yyyy-MM), or from/to (inclusive).
 */
@RestController
@RequestMapping("/api/admin/pos")
@Tag(name = "Admin: POS history")
public class AdminPosController {

    private final PosReportService pos;

    public AdminPosController(PosReportService pos) {
        this.pos = pos;
    }

    private static Filter filter(LocalDate date, String month, LocalDate from, LocalDate to, Long stylistId, Long customerId, String status) {
        if (date != null) { from = date; to = date; }
        else if (month != null && !month.isBlank()) {
            try {
                YearMonth ym = YearMonth.parse(month.trim());
                from = ym.atDay(1);
                to = ym.atEndOfMonth();
            } catch (DateTimeParseException e) {
                throw new BusinessRuleException("month must look like 2026-03.");
            }
        }
        return new Filter(from, to, stylistId, customerId, status == null || status.isBlank() ? null : status);
    }

    @Operation(summary = "Available date ranges, record counts and the stylist list (for filters)")
    @GetMapping("/meta")
    public Meta meta() { return pos.meta(); }

    @Operation(summary = "Excel import history: rows read, loaded and skipped per imported file")
    @GetMapping("/imports")
    public List<ImportBatch> imports() { return pos.imports(); }

    @Operation(summary = "Dashboard totals for the selected period")
    @GetMapping("/summary")
    public Summary summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           @RequestParam(required = false) String month,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Long stylistId,
                           @RequestParam(required = false) Long customerId) {
        return pos.summary(filter(date, month, from, to, stylistId, customerId, null));
    }

    @Operation(summary = "Stylist-wise performance")
    @GetMapping("/by-stylist")
    public List<StylistStat> byStylist(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                       @RequestParam(required = false) String month,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                       @RequestParam(required = false) Long stylistId,
                                       @RequestParam(required = false) Long customerId) {
        return pos.byStylist(filter(date, month, from, to, stylistId, customerId, null));
    }

    @Operation(summary = "Hour-wise statistics (by appointment start hour)")
    @GetMapping("/by-hour")
    public List<HourStat> byHour(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                 @RequestParam(required = false) String month,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam(required = false) Long stylistId,
                                 @RequestParam(required = false) Long customerId) {
        return pos.byHour(filter(date, month, from, to, stylistId, customerId, null));
    }

    @Operation(summary = "Daily (DAY, needs a range of at most a year) or monthly (MONTH) report")
    @GetMapping("/report")
    public List<PeriodStat> report(@RequestParam(defaultValue = "MONTH") String granularity,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                   @RequestParam(required = false) String month,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(required = false) Long stylistId,
                                   @RequestParam(required = false) Long customerId) {
        return pos.report(filter(date, month, from, to, stylistId, customerId, null), granularity);
    }

    @Operation(summary = "Customer-wise service history (phones masked)")
    @GetMapping("/customers")
    public PageResponse<CustomerRow> customers(@RequestParam(required = false) String q,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                               @RequestParam(required = false) String month,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                               @RequestParam(required = false) Long stylistId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return pos.customers(filter(date, month, from, to, stylistId, null, null), q, page, size);
    }

    @Operation(summary = "One customer with their full appointment history (full phone number)")
    @GetMapping("/customers/{id}")
    public CustomerDetail customer(@PathVariable long id) { return pos.customer(id); }

    @Operation(summary = "Appointment details (phones masked)")
    @GetMapping("/appointments")
    public PageResponse<AppointmentRow> appointments(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                     @RequestParam(required = false) String month,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                     @RequestParam(required = false) Long stylistId,
                                                     @RequestParam(required = false) Long customerId,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return pos.appointments(filter(date, month, from, to, stylistId, customerId, status), q, page, size);
    }

    @Operation(summary = "Call log (phones masked)")
    @GetMapping("/calls")
    public PageResponse<CallRow> calls(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                       @RequestParam(required = false) String month,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        Filter f = filter(date, month, from, to, null, null, null);
        return pos.calls(f.from(), f.to(), q, page, size);
    }

    @Operation(summary = "Call-log totals and calls per hour of day")
    @GetMapping("/calls/summary")
    public CallSummary callSummary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                   @RequestParam(required = false) String month,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Filter f = filter(date, month, from, to, null, null, null);
        return pos.callSummary(f.from(), f.to());
    }

    @Operation(summary = "Service lines from the by-stylist / by-hour / by-customer extracts, with payment details. "
            + "These extracts are small samples, so totals from them are NOT salon revenue.")
    @GetMapping("/service-lines")
    public PageResponse<ServiceLineRow> serviceLines(@RequestParam(required = false) String status,
                                                     @RequestParam(defaultValue = "false") boolean includeBlocked,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                     @RequestParam(required = false) String month,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                     @RequestParam(required = false) Long stylistId,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return pos.serviceLines(filter(date, month, from, to, stylistId, null, status), q, includeBlocked, page, size);
    }
}
