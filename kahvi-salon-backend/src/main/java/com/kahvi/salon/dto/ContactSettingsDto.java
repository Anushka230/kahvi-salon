package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record ContactSettingsDto(@NotBlank @Size(max = 150) String name, @NotBlank @Size(max = 255) String address,
                                  @NotBlank @Size(max = 40) String phone, @Email @Size(max = 255) String email) { }
