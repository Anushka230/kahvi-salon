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
    private final PosOverlay pos;

    public DashboardServiceImpl(AppointmentRepository appointments, PaymentRepository payments, SalonProperties props, Clock clock, PosOverlay pos) {
        this.appointments = appointments;
        this.payments = payments;
        this.props = props;
        this.clock = clock;
        this.pos = pos;
    }

    @Override
    public DashboardSummary summary() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(props.timezone()));
        Instant dayStart = today.atStartOfDay(props.timezone()).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(props.timezone()).toInstant();
        // Appointments imported from the POS are added to the counts (never to revenue: the exports hold no payments for them).
        PosOverlay.StatusCounts history = pos.total();
        PosOverlay.StatusCounts historyToday = pos.between(today, today);
        return new DashboardSummary(
                appointments.count() + history.all(),
                appointments.countByStartAtGreaterThanEqualAndStartAtLessThan(dayStart, dayEnd) + historyToday.all(),
                appointments.countByStatusInAndStartAtGreaterThanEqual(AppointmentStatus.ACTIVE, now) + pos.upcomingFrom(today),
                appointments.countByStatus(AppointmentStatus.PENDING) + history.pending(),
                appointments.countByStatus(AppointmentStatus.CANCELLED) + history.cancelled(),
                appointments.countByStatus(AppointmentStatus.COMPLETED) + history.completed(),
                appointments.countByStatus(AppointmentStatus.NO_SHOW),
                payments.totalRevenue().add(pos.paymentsTotal()),   // + payments imported from the POS extracts   // only actually recorded payments; never estimated from prices
                appointments.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(dayStart, dayEnd),   // bookings made today
                payments.sumBetween(dayStart, dayEnd).add(pos.paymentsOn(today)));   // money collected today
    }
}
