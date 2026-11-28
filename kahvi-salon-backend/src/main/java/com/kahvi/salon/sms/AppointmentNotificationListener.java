package com.kahvi.salon.sms;

import com.kahvi.salon.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends SMS only AFTER the appointment transaction has committed, so a rollback never notifies anyone. */
@Component
public class AppointmentNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(AppointmentNotificationListener.class);

    private final NotificationService notifications;

    public AppointmentNotificationListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAdminAlert(AdminAlertEvent e) {
        try {
            notifications.notifyAdmin(e.appointmentId(), e.kind());
        } catch (Exception ex) {
            log.error("Failed to create {} alert for appointment {}", e.kind(), e.appointmentId(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(AppointmentNotificationEvent e) {
        try {
            notifications.send(e.appointmentId(), e.type());
        } catch (Exception ex) {
            log.error("Failed to process {} notification for appointment {}", e.type(), e.appointmentId(), ex);
        }
        if (e.type() == com.kahvi.salon.entity.SmsMessageType.BOOKED) {   // a new booking: alert the owner too (independent of the customer's SMS)
            try {
                notifications.notifyAdminOfNewBooking(e.appointmentId());
            } catch (Exception ex) {
                log.error("Failed to notify admin of new booking {}", e.appointmentId(), ex);
            }
        }
    }
}
