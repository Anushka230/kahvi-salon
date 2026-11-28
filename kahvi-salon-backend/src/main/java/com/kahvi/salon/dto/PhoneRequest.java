package com.kahvi.salon.dto;

import jakarta.validation.constraints.NotBlank;

public record PhoneRequest(@NotBlank String phone) { }
