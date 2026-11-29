package com.kahvi.salon.service;

import com.kahvi.salon.dto.GalleryPhotoRequest;
import com.kahvi.salon.dto.GalleryPhotoResponse;
import com.kahvi.salon.entity.GalleryCategory;

import java.util.List;
import java.util.UUID;

public interface GalleryService {
    List<GalleryPhotoResponse> list(GalleryCategory categoryOrNull);
    GalleryPhotoResponse create(GalleryPhotoRequest request);
    GalleryPhotoResponse update(UUID id, GalleryPhotoRequest request);
    void delete(UUID id);
}
