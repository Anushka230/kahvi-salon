package com.kahvi.salon.service;

import com.kahvi.salon.entity.SmsMessageType;

import java.util.UUID;

public interface NotificationService {
    /** Idempotent: a second call for the same logical message is ignored (dedupe key). */
    void send(UUID appointmentId, SmsMessageType type);
    /** Creates the dashboard alert and (if configured) texts the owner about a new booking. Idempotent. */
    void notifyAdminOfNewBooking(UUID appointmentId);

    /** kind: NEW_BOOKING, CUSTOMER_CANCELLED, PAYMENT_RECEIVED, REFUND_DUE, PAYMENT_MISMATCH. Idempotent per (kind, appointment). */
    void notifyAdmin(UUID appointmentId, String kind);
    int sendDueReminders();
    int retryFailed();
}
