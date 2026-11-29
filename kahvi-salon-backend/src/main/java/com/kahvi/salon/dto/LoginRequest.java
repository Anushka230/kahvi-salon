package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record LoginRequest(/** email OR (customers only) mobile number. */ @NotBlank @jakarta.validation.constraints.Size(max = 255) String email, @NotBlank String password) { }
