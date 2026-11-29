package com.kahvi.salon.dto;

import com.kahvi.salon.entity.*;
import com.kahvi.salon.validation.ValidPhone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;

public record DashboardSummary(long totalAppointments, long todaysAppointments, long upcomingAppointments,
                               long pendingAppointments, long cancelledAppointments, long completedAppointments,
                               long noShowAppointments, BigDecimal revenue,
                               long bookedToday, BigDecimal collectedToday) { }
