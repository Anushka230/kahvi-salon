package com.kahvi.salon.dto;

import jakarta.validation.constraints.NotBlank;

public record RazorpayVerifyRequest(@NotBlank String reference, @NotBlank String orderId, @NotBlank String paymentId, @NotBlank String signature) { }
