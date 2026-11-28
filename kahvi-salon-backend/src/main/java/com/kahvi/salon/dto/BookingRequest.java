package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

/** Note what is NOT here: price, duration, status. The server derives them from the database. */
public record BookingRequest(
        @NotNull UUID serviceId,
        UUID staffId,
        @NotNull OffsetDateTime startsAt,
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @ValidPhone String phone,
        @Size(max = 1000) String specialRequests,
        boolean smsConsent) { }
