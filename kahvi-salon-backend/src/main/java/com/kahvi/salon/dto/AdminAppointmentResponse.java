package com.kahvi.salon.dto;

import com.kahvi.salon.entity.AppointmentStatus;
import com.kahvi.salon.entity.CancelledBy;
import com.kahvi.salon.entity.PaymentMethod;
import com.kahvi.salon.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** paymentMethod = what the customer chose at booking; paidVia = how money was actually collected (ONLINE_CARD, CASH, CARD, OTHER). */
public record AdminAppointmentResponse(
        UUID id, String referenceNumber, AppointmentStatus status,
        UUID serviceId, String serviceName, UUID staffId, String staffName,
        OffsetDateTime startsAt, OffsetDateTime endsAt, int durationMinutes,
        BigDecimal price, BigDecimal amountPaid,
        String customerName, String customerEmail, String customerPhone,
        String specialRequests, boolean smsConsent, String cancelReason, OffsetDateTime createdAt,
        PaymentMethod paymentMethod, PaymentStatus paymentStatus, String paidVia, CancelledBy cancelledBy) { }
