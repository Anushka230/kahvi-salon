package com.kahvi.salon.controller;

import com.kahvi.salon.exception.ApiException;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.pos.ImportDtos.Preview;
import com.kahvi.salon.pos.ImportDtos.Result;
import com.kahvi.salon.pos.PosImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Excel import of the POS history. ADMIN-only (SecurityConfig: /api/admin/**).
 * Upload gives a preview and stores nothing in the history tables; only confirm writes, in one checked transaction.
 */
@RestController
@RequestMapping("/api/admin/pos/import")
@Tag(name = "Admin: POS Excel import")
public class AdminPosImportController {

    private final PosImportService imports;

    public AdminPosImportController(PosImportService imports) {
        this.imports = imports;
    }

    @Operation(summary = "Upload one Excel file and get a validation preview (nothing is imported yet)")
    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Preview preview(@RequestPart("file") MultipartFile file, Authentication auth) throws IOException {
        if (file == null || file.isEmpty()) throw new BusinessRuleException("Choose an Excel file to upload.");
        return imports.preview(file.getOriginalFilename(), file.getBytes(), auth.getName());
    }

    @Operation(summary = "Import a previewed file. Writes only the POS history tables, never bookings or payments.")
    @PostMapping("/{jobId}/confirm")
    public Result confirm(@PathVariable UUID jobId, Authentication auth) {
        try {
            return imports.confirm(jobId, auth.getName());
        } catch (ApiException e) {
            throw e;   // the upload is still waiting; the admin can read the message and retry or cancel
        } catch (RuntimeException e) {
            imports.markFailed(jobId, "The import failed its checks and was rolled back. Nothing was imported.");
            throw new BusinessRuleException("The import failed its checks and was rolled back. Nothing was imported.");
        }
    }

    @Operation(summary = "Cancel a previewed upload")
    @DeleteMapping("/{jobId}")
    public void cancel(@PathVariable UUID jobId) { imports.cancel(jobId); }
}
