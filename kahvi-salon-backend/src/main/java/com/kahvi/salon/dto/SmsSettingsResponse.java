package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

/** Credentials are environment-only; this reports which provider is active, never the secrets. */
public record SmsSettingsResponse(boolean enabled, int reminderHours, String provider) { }
