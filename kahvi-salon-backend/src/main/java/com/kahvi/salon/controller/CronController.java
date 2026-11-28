package com.kahvi.salon.controller;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.exception.ApiException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.service.NotificationService;
import com.kahvi.salon.service.PaymentService;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Serverless hosts (e.g. Vercel) put instances to sleep, so the in-process @Scheduled jobs cannot be relied on there.
 * A platform cron calls this endpoint instead. Both operations are idempotent (dedupe keys), so overlapping with
 * the in-process scheduler is harmless.
 */
@RestController
@Hidden
public class CronController {

    private final NotificationService notifications;
    private final AppProperties.Cron cron;
    private final PaymentService payments;

    public CronController(NotificationService notifications, AppProperties.Cron cron, PaymentService payments) {
        this.payments = payments;
        this.notifications = notifications;
        this.cron = cron;
    }

    @GetMapping("/api/internal/cron/sms")
    public Map<String, Integer> run(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String secret = cron.secret();
        if (secret == null || secret.isBlank()) throw new NotFoundException("Not found");   // disabled unless configured
        byte[] expected = ("Bearer " + secret).getBytes(StandardCharsets.UTF_8);
        byte[] given = authorization == null ? new byte[0] : authorization.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, given)) throw new ApiException(HttpStatus.UNAUTHORIZED, "Unauthorized");
        return Map.of("reminders", notifications.sendDueReminders(), "retried", notifications.retryFailed(), "expiredHolds", payments.expireStaleHolds());
    }
}
