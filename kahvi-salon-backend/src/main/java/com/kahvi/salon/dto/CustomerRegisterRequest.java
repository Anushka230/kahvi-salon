package com.kahvi.salon.dto;

import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Public sign-up for the customer site. */
public record CustomerRegisterRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @ValidPhone String phone,
        @NotBlank @Size(min = 8, max = 72, message = "Password must be at least 8 characters") String password) { }
