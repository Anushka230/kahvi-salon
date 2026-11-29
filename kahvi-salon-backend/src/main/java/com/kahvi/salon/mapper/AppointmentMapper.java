package com.kahvi.salon.mapper;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.AdminAppointmentResponse;
import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.dto.SmsLogResponse;
import com.kahvi.salon.entity.Appointment;
import com.kahvi.salon.entity.SmsLog;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;

@Component
public class AppointmentMapper {

    private final SalonProperties props;

    public AppointmentMapper(SalonProperties props) {
        this.props = props;
    }

    /** Instants are always presented in the salon's local zone (America/Chicago), with the correct DST offset. */
    public OffsetDateTime local(Instant i) {
        return i == null ? null : i.atZone(props.timezone()).toOffsetDateTime();
    }

    /** Customer-facing view: deliberately omits the customer's email and phone. */
    public AppointmentResponse toPublic(Appointment a) {
        return new AppointmentResponse(a.getReferenceNumber(), a.getStatus(), a.getService().getName(), a.getStaff().getFullName(),
                local(a.getStartAt()), local(a.getEndAt()), a.getDurationMinutes(), a.getPriceSnapshot(),
                a.getCustomer().getFullName(), a.isSmsConsent(), a.getSpecialRequests(), a.getPaymentMethod(), a.getPaymentStatus(),
                a.getCancelledBy(), local(a.getUpdatedAt()));
    }

    public AdminAppointmentResponse toAdmin(Appointment a, BigDecimal amountPaid, String paidVia) {
        return new AdminAppointmentResponse(a.getId(), a.getReferenceNumber(), a.getStatus(),
                a.getService().getId(), a.getService().getName(), a.getStaff().getId(), a.getStaff().getFullName(),
                local(a.getStartAt()), local(a.getEndAt()), a.getDurationMinutes(), a.getPriceSnapshot(), amountPaid,
                a.getCustomer().getFullName(), a.getCustomer().getEmail(), a.getCustomer().getPhone(),
                a.getSpecialRequests(), a.isSmsConsent(), a.getCancelReason(), local(a.getCreatedAt()),
                a.getPaymentMethod(), a.getPaymentStatus(), paidVia, a.getCancelledBy());
    }

    public SmsLogResponse toResponse(SmsLog l) {
        return new SmsLogResponse(l.getId(), l.getAppointment() == null ? null : l.getAppointment().getReferenceNumber(),
                l.getRecipient(), l.getMessageType(), l.getStatus(), l.getProvider(), l.getProviderReference(),
                l.getErrorDetails(), l.getAttempts(), l.getCreatedAt(), l.getSentAt());
    }
}
