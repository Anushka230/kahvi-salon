package com.kahvi.salon.service;

import com.kahvi.salon.dto.AvailabilityResponse;
import com.kahvi.salon.entity.SalonService;
import com.kahvi.salon.entity.Staff;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface AvailabilityService {
    /** Public availability for a service on a date; staffId null = any specialist. */
    AvailabilityResponse getAvailability(UUID serviceId, UUID staffId, LocalDate date);

    /** @return a human-readable reason when the date cannot be booked (past, too far ahead, holiday, closed), else null. */
    String dateProblem(LocalDate date);

    /** Re-validates one exact start time for one specialist; ignoredAppointmentId is excluded (rescheduling). */
    boolean isStartAvailable(Staff staff, SalonService service, Instant start, UUID ignoredAppointmentId);
}
