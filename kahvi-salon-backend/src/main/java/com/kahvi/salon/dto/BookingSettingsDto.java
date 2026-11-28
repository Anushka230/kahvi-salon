package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record BookingSettingsDto(
        @Min(1) @Max(365) int maxAdvanceDays,
        @Min(0) @Max(168) int minNoticeHours,
        @Min(0) @Max(120) int bufferMinutes,
        @Min(5) @Max(120) int slotIntervalMinutes,
        @Min(0) @Max(168) int cancellationMinHoursBefore,
        @Size(max = 500) String cancellationPolicyText) { }
