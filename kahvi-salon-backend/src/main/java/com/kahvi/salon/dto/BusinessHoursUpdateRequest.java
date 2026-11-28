package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record BusinessHoursUpdateRequest(boolean verified,
        @NotNull @Size(min = 7, max = 7, message = "Provide all 7 days") @Valid List<BusinessHoursDto> hours) { }
