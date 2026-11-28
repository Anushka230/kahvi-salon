package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record StaffRequest(
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 255) String specialization,
        @Size(max = 500) String photoUrl,
        boolean active,
        @Valid List<TimeWindowDto> availability,
        @Valid List<BreakDto> breaks) { }
