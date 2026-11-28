package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record StaffResponse(UUID id, String fullName, String specialization, String photoUrl, boolean active,
                            List<TimeWindowDto> availability, List<BreakDto> breaks) { }
