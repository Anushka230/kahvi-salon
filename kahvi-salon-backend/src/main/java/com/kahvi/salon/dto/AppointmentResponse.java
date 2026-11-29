package com.kahvi.salon.dto;

import com.kahvi.salon.entity.AppointmentStatus;
import com.kahvi.salon.entity.CancelledBy;
import com.kahvi.salon.entity.PaymentMethod;
import com.kahvi.salon.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AppointmentResponse(String referenceNumber, AppointmentStatus status, String serviceName, String staffName,
                                  OffsetDateTime startsAt, OffsetDateTime endsAt, int durationMinutes, BigDecimal estimatedPrice,
                                  String customerName, boolean smsConsent, String specialRequests,
                                  PaymentMethod paymentMethod, PaymentStatus paymentStatus,
                                  CancelledBy cancelledBy, OffsetDateTime updatedAt) { }
