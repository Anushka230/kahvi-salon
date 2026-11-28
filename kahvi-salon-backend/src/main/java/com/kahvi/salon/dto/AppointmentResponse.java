package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record AppointmentResponse(String referenceNumber, AppointmentStatus status, String serviceName, String staffName,
                                  OffsetDateTime startsAt, OffsetDateTime endsAt, int durationMinutes, BigDecimal estimatedPrice,
                                  String customerName, boolean smsConsent, String specialRequests) { }
