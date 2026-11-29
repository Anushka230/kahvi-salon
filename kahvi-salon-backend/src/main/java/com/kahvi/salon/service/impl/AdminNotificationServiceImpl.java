package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.AdminNotificationResponse;
import com.kahvi.salon.dto.NotificationFeed;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.repository.AdminNotificationRepository;
import com.kahvi.salon.service.AdminNotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AdminNotificationServiceImpl implements AdminNotificationService {

    private final AdminNotificationRepository repo;

    public AdminNotificationServiceImpl(AdminNotificationRepository repo) {
        this.repo = repo;
    }

    @Override
    public NotificationFeed feed(int limit) {
        var items = repo.findAllByOrderByCreatedAtDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 100))).stream()
                .map(n -> new AdminNotificationResponse(n.getId(), n.getType(), n.getMessage(), n.getAppointmentId(), n.getReferenceNumber(), n.isRead(), n.getCreatedAt()))
                .toList();
        return new NotificationFeed(repo.countByReadFalse(), items);
    }

    @Override @Transactional
    public void markRead(UUID id) {
        var n = repo.findById(id).orElseThrow(() -> new NotFoundException("Notification not found"));
        n.setRead(true);
    }

    @Override @Transactional
    public void markAllRead() {
        repo.markAllRead();
    }
}
