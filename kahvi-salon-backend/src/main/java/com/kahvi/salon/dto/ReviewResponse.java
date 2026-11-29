package com.kahvi.salon.dto;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(UUID id, String authorName, int rating, String text, String source, boolean published, Instant createdAt) { }
