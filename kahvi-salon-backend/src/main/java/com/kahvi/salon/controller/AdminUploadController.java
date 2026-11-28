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
@RequestMapping("/api/admin/uploads")
@Tag(name = "Admin: uploads")
public class AdminUploadController {

    private final FileStorageService storage;

    public AdminUploadController(FileStorageService storage) {
        this.storage = storage;
    }


    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a JPEG/PNG/WebP image (max 5 MB); returns its URL")
    public UploadResponse upload(@RequestParam("file") MultipartFile file) { return new UploadResponse(storage.storeImage(file)); }
}
