package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.refundedAt is null")
    java.math.BigDecimal totalRevenue();
    @Query("select p from Payment p where p.appointment.id in :ids and p.refundedAt is null")
    List<Payment> activeForAppointments(@Param("ids") java.util.Collection<UUID> ids);
    boolean existsByAppointmentId(UUID appointmentId);
    boolean existsByProviderReference(String providerReference);
    List<Payment> findByAppointmentId(UUID appointmentId);
    Optional<Payment> findFirstByAppointmentIdAndRefundedAtIsNullOrderByRecordedAtDesc(UUID appointmentId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.appointment.id = :appointmentId and p.refundedAt is null")
    java.math.BigDecimal sumForAppointment(@Param("appointmentId") UUID appointmentId);
}
