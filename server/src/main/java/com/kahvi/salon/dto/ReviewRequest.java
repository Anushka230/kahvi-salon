package com.kahvi.salon.dto;

import jakarta.validation.constraints.*;

/** Reviews are entered by the owner from genuine customer feedback (with the customer's permission). */
public record ReviewRequest(
        @NotBlank @Size(max = 100) String authorName,
        @Min(1) @Max(5) int rating,
        @NotBlank @Size(max = 1500) String text,
        @Size(max = 60) String source,
        boolean published) { }
