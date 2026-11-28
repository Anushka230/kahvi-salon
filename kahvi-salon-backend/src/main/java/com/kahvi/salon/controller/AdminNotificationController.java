package com.kahvi.salon.controller;

import com.kahvi.salon.dto.NotificationFeed;
import com.kahvi.salon.service.AdminNotificationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/notifications")
@Tag(name = "Admin: notifications")
public class AdminNotificationController {

    private final AdminNotificationService notifications;

    public AdminNotificationController(AdminNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public NotificationFeed feed(@RequestParam(defaultValue = "30") int limit) { return notifications.feed(limit); }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable UUID id) { notifications.markRead(id); }

    @PutMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll() { notifications.markAllRead(); }
}
