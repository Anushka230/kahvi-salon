package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.DashboardSummary;
import com.kahvi.salon.entity.AppointmentStatus;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.PaymentRepository;
import com.kahvi.salon.service.DashboardService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {

    private final AppointmentRepository appointments;
    private final PaymentRepository payments;
    private final SalonProperties props;
    private final Clock clock;

    public DashboardServiceImpl(AppointmentRepository appointments, PaymentRepository payments, SalonProperties props, Clock clock) {
        this.appointments = appointments;
        this.payments = payments;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public DashboardSummary summary() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(props.timezone()));
        Instant dayStart = today.atStartOfDay(props.timezone()).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(props.timezone()).toInstant();
        return new DashboardSummary(
                appointments.count(),
                appointments.countByStartAtGreaterThanEqualAndStartAtLessThan(dayStart, dayEnd),
                appointments.countByStatusInAndStartAtGreaterThanEqual(AppointmentStatus.ACTIVE, now),
                appointments.countByStatus(AppointmentStatus.PENDING),
                appointments.countByStatus(AppointmentStatus.CANCELLED),
                appointments.countByStatus(AppointmentStatus.COMPLETED),
                appointments.countByStatus(AppointmentStatus.NO_SHOW),
                payments.totalRevenue(),   // only actually recorded payments; never estimated from prices
                appointments.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(dayStart, dayEnd),   // bookings made today
                payments.sumBetween(dayStart, dayEnd));   // money collected today
    }
}
