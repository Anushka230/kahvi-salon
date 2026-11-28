package com.kahvi.salon.service;

import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {
    /** Validates (type, size, magic bytes) and stores an image; returns its public URL. */
    String storeImage(MultipartFile file);
}
