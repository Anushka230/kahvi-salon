package com.kahvi.salon.dto;

import jakarta.validation.constraints.Size;

/** Where the salon owner gets new-booking alerts. The phone is normalised to E.164 by the server; blank = no SMS. */
public record AdminNotifySettingsDto(boolean enabled, @Size(max = 30) String phone) { }
