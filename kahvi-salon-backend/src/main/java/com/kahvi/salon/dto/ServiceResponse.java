package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record ServiceResponse(UUID id, UUID categoryId, String categoryName, String name, String description,
                              BigDecimal price, int durationMinutes, String imageUrl, boolean active, int sortOrder) { }
