package com.kahvi.salon.dto;

import jakarta.validation.constraints.NotBlank;

public record MockPaymentRequest(@NotBlank String reference, @NotBlank String session) { }
