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
@RequestMapping("/api/admin/gallery")
@Tag(name = "Admin: gallery")
public class AdminGalleryController {

    private final GalleryService gallery;

    public AdminGalleryController(GalleryService gallery) {
        this.gallery = gallery;
    }


    @GetMapping
    public List<GalleryPhotoResponse> list() { return gallery.list(null); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GalleryPhotoResponse create(@Valid @RequestBody GalleryPhotoRequest request) { return gallery.create(request); }

    @PutMapping("/{id}")
    public GalleryPhotoResponse update(@PathVariable UUID id, @Valid @RequestBody GalleryPhotoRequest request) {
        return gallery.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { gallery.delete(id); }
}
