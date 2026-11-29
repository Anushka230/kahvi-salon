package com.kahvi.salon.scheduler;

import com.kahvi.salon.service.NotificationService;
import com.kahvi.salon.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background jobs. Disable with app.scheduling.enabled=false (e.g. in tests). */
@Component
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SmsScheduler {

    private static final Logger log = LoggerFactory.getLogger(SmsScheduler.class);

    private final NotificationService notifications;
    private final PaymentService payments;

    public SmsScheduler(NotificationService notifications, PaymentService payments) {
        this.notifications = notifications;
        this.payments = payments;
    }

    /** Releases time slots held by online checkouts that were never paid. */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT5M")
    public void expireUnpaidHolds() {
        int n = payments.expireStaleHolds();
        if (n > 0) log.info("Released {} unpaid online booking(s)", n);
    }

    /** Reminders go out 5h (configurable) before the visit; checked every 5 minutes. The dedupe key makes repeated runs harmless. */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
    public void sendReminders() {
        int n = notifications.sendDueReminders();
        if (n > 0) log.info("Processed {} reminder candidate(s)", n);
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void retryFailedSms() {
        int n = notifications.retryFailed();
        if (n > 0) log.info("Retried {} failed SMS", n);
    }
}
