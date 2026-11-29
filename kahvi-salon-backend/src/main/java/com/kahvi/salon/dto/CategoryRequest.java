package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record CategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @Min(0) int sortOrder) { }
