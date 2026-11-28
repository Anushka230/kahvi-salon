package com.kahvi.salon.service;

import com.kahvi.salon.dto.NotificationFeed;

import java.util.UUID;

public interface AdminNotificationService {
    NotificationFeed feed(int limit);
    void markRead(UUID id);
    void markAllRead();
}
