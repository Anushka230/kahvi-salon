package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record ContactRequest(@NotBlank @Size(max = 150) String name, @NotBlank @Email @Size(max = 255) String email,
                             @Size(max = 30) String phone, @NotBlank @Size(max = 2000) String message) { }
