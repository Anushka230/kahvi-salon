package com.kahvi.salon.dto;

import java.util.List;

public record CustomerDetail(CustomerSummary customer, String notes, List<AdminAppointmentResponse> appointments) { }
