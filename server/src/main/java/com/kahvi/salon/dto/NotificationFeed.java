package com.kahvi.salon.dto;

import java.util.List;

public record NotificationFeed(long unreadCount, List<AdminNotificationResponse> items) { }
