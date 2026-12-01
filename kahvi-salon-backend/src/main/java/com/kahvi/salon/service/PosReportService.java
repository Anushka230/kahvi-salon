package com.kahvi.salon.service;

import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.dto.PosDtos.*;

import java.time.LocalDate;
import java.util.List;

/** Read-only reporting over the imported POS history. */
public interface PosReportService {

    /** Optional filters; null means "no restriction". Dates are inclusive, in salon-local time. */
    record Filter(LocalDate from, LocalDate to, Long stylistId, Long customerId, String status) { }

    Meta meta();

    /** Excel import history, newest first. */
    List<ImportBatch> imports();

    Summary summary(Filter f);

    List<StylistStat> byStylist(Filter f);

    List<HourStat> byHour(Filter f);

    /** granularity: DAY or MONTH. */
    List<PeriodStat> report(Filter f, String granularity);

    PageResponse<CustomerRow> customers(Filter f, String q, int page, int size);

    CustomerDetail customer(long id);

    PageResponse<AppointmentRow> appointments(Filter f, String q, int page, int size);

    PageResponse<CallRow> calls(LocalDate from, LocalDate to, String q, int page, int size);

    CallSummary callSummary(LocalDate from, LocalDate to);

    PageResponse<ServiceLineRow> serviceLines(Filter f, String q, boolean includeBlocked, int page, int size);
}
