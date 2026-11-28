package com.kahvi.salon.service;

import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.dto.BookingRequest;
import com.kahvi.salon.dto.PublicCancelRequest;

public interface AppointmentService {
    AppointmentResponse book(BookingRequest request);
    /** Reference number AND the booking phone number are both required; anything else is a generic 404. */
    AppointmentResponse lookup(String referenceNumber, String phone);
    AppointmentResponse cancelByCustomer(String referenceNumber, PublicCancelRequest request);
}
