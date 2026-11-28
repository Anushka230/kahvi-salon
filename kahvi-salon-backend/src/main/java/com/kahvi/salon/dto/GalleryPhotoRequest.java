package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record GalleryPhotoRequest(@NotNull GalleryCategory category, @Size(max = 150) String title,
                                  @NotBlank @Size(max = 500) String imageUrl, @Min(0) int sortOrder) { }
