package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record AdminAppointmentResponse(
        UUID id, String referenceNumber, AppointmentStatus status,
        UUID serviceId, String serviceName, UUID staffId, String staffName,
        OffsetDateTime startsAt, OffsetDateTime endsAt, int durationMinutes,
        BigDecimal price, BigDecimal amountPaid,
        String customerName, String customerEmail, String customerPhone,
        String specialRequests, boolean smsConsent, String cancelReason, OffsetDateTime createdAt) { }
