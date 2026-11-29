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
@RequestMapping("/api")
@Tag(name = "Public catalog")
public class CatalogController {

    private final CatalogService catalog;
    private final StaffService staff;
    private final GalleryService gallery;

    public CatalogController(CatalogService catalog, StaffService staff, GalleryService gallery) {
        this.catalog = catalog;
        this.staff = staff;
        this.gallery = gallery;
    }


    @GetMapping("/services")
    @Operation(summary = "Active services (price null = contact salon for pricing)")
    public List<ServiceResponse> services() { return catalog.listActiveServices(); }

    @GetMapping("/services/{id}")
    public ServiceResponse service(@PathVariable UUID id) { return catalog.getActiveService(id); }

    @GetMapping("/service-categories")
    public List<CategoryResponse> categories() { return catalog.listCategories(); }

    @GetMapping("/staff")
    @Operation(summary = "Active specialists")
    public List<StaffResponse> staff() { return staff.listActive(); }

    @GetMapping("/gallery")
    @Operation(summary = "Gallery photos, optionally by category")
    public List<GalleryPhotoResponse> gallery(@RequestParam(required = false) GalleryCategory category) {
        return gallery.list(category);
    }
}
