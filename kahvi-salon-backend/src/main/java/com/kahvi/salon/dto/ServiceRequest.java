package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

/** Price and duration are only accepted from admins; public booking never reads them from the client. */
public record ServiceRequest(
        @NotNull UUID categoryId,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price,
        @Min(5) @Max(720) int durationMinutes,
        @Size(max = 500) String imageUrl,
        boolean active,
        @Min(0) int sortOrder) { }
