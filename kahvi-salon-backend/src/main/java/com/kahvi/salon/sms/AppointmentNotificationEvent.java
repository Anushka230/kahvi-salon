package com.kahvi.salon.sms;

import com.kahvi.salon.entity.SmsMessageType;

import java.util.UUID;

public record AppointmentNotificationEvent(UUID appointmentId, SmsMessageType type) { }
