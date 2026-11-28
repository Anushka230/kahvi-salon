package com.kahvi.salon.service;

import com.kahvi.salon.entity.SmsMessageType;

import java.util.UUID;

public interface NotificationService {
    /** Idempotent: a second call for the same logical message is ignored (dedupe key). */
    void send(UUID appointmentId, SmsMessageType type);
    int sendDueReminders();
    int retryFailed();
}
