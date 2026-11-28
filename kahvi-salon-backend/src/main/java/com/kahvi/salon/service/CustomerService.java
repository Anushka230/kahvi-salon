package com.kahvi.salon.service;

import com.kahvi.salon.dto.CustomerDetail;
import com.kahvi.salon.dto.CustomerSummary;
import com.kahvi.salon.dto.PageResponse;

import java.util.UUID;

public interface CustomerService {
    PageResponse<CustomerSummary> search(String q, int page, int size);
    CustomerDetail detail(UUID id);
    CustomerDetail updateNotes(UUID id, String notes);
    /** All customers as CSV (spreadsheet-formula-safe). */
    String exportCsv();
}
