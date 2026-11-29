package com.kahvi.salon.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminNotificationResponse(UUID id, String type, String message, UUID appointmentId, String referenceNumber, boolean read, Instant createdAt) { }
