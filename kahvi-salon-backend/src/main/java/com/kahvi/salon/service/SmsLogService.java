package com.kahvi.salon.service;

import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.dto.SmsLogResponse;

public interface SmsLogService {
    PageResponse<SmsLogResponse> list(int page, int size);
}
