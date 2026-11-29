package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.dto.SmsLogResponse;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.SmsLogRepository;
import com.kahvi.salon.service.SmsLogService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SmsLogServiceImpl implements SmsLogService {

    private final SmsLogRepository logs;
    private final AppointmentMapper mapper;

    public SmsLogServiceImpl(SmsLogRepository logs, AppointmentMapper mapper) {
        this.logs = logs;
        this.mapper = mapper;
    }

    @Override
    public PageResponse<SmsLogResponse> list(int page, int size) {
        return PageResponse.of(logs.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                .map(mapper::toResponse));
    }
}
