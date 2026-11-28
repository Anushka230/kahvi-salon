package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record SmsLogResponse(UUID id, String appointmentReference, String recipient, SmsMessageType messageType, SmsStatus status,
                             String provider, String providerReference, String errorDetails, int attempts, Instant createdAt, Instant sentAt) { }
