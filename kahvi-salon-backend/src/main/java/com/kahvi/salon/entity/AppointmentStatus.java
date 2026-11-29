package com.kahvi.salon.entity;

import java.util.Set;

public enum AppointmentStatus {
    PENDING, CONFIRMED, COMPLETED, CANCELLED, NO_SHOW;

    /** Statuses that occupy a specialist's calendar. */
    public static final Set<AppointmentStatus> ACTIVE = Set.of(PENDING, CONFIRMED);

    public boolean isActive() { return ACTIVE.contains(this); }
}
