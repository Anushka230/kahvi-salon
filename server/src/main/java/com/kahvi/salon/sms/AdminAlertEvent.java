package com.kahvi.salon.sms;

import java.util.UUID;

/** An owner-facing alert about an appointment: NEW_BOOKING, CUSTOMER_CANCELLED, PAYMENT_RECEIVED, REFUND_DUE, PAYMENT_MISMATCH. */
public record AdminAlertEvent(UUID appointmentId, String kind) { }
