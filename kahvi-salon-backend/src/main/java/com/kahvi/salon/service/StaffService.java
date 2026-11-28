package com.kahvi.salon.service;

import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.StaffResponse;

import java.util.List;
import java.util.UUID;

public interface StaffService {
    List<StaffResponse> listActive();
    List<StaffResponse> listAll();
    StaffResponse get(UUID id);
    StaffResponse create(StaffRequest request);
    StaffResponse update(UUID id, StaffRequest request);
    void delete(UUID id);
}
