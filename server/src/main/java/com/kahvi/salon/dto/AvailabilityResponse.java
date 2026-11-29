package com.kahvi.salon.dto;

import java.time.LocalDate;
import java.util.List;

/** slots = times that can be booked; busy = times inside opening hours that are already taken (shown greyed out). */
public record AvailabilityResponse(LocalDate date, boolean open, String message, List<SlotResponse> slots, List<SlotResponse> busy) {
    public AvailabilityResponse(LocalDate date, boolean open, String message, List<SlotResponse> slots) {
        this(date, open, message, slots, List.of());
    }
}
