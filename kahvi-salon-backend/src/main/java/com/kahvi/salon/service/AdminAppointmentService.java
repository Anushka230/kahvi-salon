package com.kahvi.salon.service;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.AppointmentStatus;

import java.time.LocalDate;
import java.util.UUID;

public interface AdminAppointmentService {
    PageResponse<AdminAppointmentResponse> search(String q, LocalDate from, LocalDate to, UUID serviceId, UUID staffId,
                                                  AppointmentStatus status, int page, int size);
    AdminAppointmentResponse get(UUID id);
    AdminAppointmentResponse confirm(UUID id);
    AdminAppointmentResponse reschedule(UUID id, RescheduleRequest request);
    AdminAppointmentResponse cancel(UUID id, String reason);
    AdminAppointmentResponse complete(UUID id, CompleteRequest request, String actor);
    AdminAppointmentResponse noShow(UUID id);
}
