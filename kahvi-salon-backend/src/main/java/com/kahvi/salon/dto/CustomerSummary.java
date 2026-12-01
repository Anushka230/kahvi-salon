package com.kahvi.salon.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerSummary(UUID id, String fullName, String email, String phone, boolean smsConsent,
                              long appointmentCount, OffsetDateTime lastAppointmentAt, OffsetDateTime createdAt,
                              java.math.BigDecimal totalSpent) { }
