package com.kahvi.salon.controller;

import com.kahvi.salon.dto.CustomerDetail;
import com.kahvi.salon.dto.CustomerNotesRequest;
import com.kahvi.salon.dto.CustomerSummary;
import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/customers")
@Tag(name = "Admin: customers")
public class AdminCustomerController {

    private final CustomerService customers;

    public AdminCustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping
    @Operation(summary = "Customers (q matches name, email or mobile)")
    public PageResponse<CustomerSummary> search(@RequestParam(required = false) String q,
                                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return customers.search(q, page, size);
    }

    @GetMapping("/{id}")
    public CustomerDetail detail(@PathVariable UUID id) { return customers.detail(id); }

    @PutMapping("/{id}/notes")
    public CustomerDetail notes(@PathVariable UUID id, @Valid @RequestBody CustomerNotesRequest request) {
        return customers.updateNotes(id, request.notes());
    }

    @GetMapping("/export")
    @Operation(summary = "Download all customers as CSV")
    public ResponseEntity<byte[]> export() {
        byte[] body = ("\uFEFF" + customers.exportCsv()).getBytes(StandardCharsets.UTF_8);   // BOM so Excel reads UTF-8
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"kahvi-customers.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }
}
