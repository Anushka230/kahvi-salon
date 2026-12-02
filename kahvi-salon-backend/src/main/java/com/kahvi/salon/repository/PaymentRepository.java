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
    /** Money collected (not refunded) between two instants, with everything needed to show it. */
    @Query("select p from Payment p join fetch p.appointment a join fetch a.customer join fetch a.service join fetch a.staff "
         + "where p.recordedAt >= :from and p.recordedAt < :to and p.refundedAt is null order by p.recordedAt")
    List<Payment> collectedBetween(@Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.recordedAt >= :from and p.recordedAt < :to and p.refundedAt is null")
    java.math.BigDecimal sumBetween(@Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    /** Money collected (not refunded) per customer: rows of [customerId, sum]. */
    @Query("select a.customer.id, sum(p.amount) from Payment p join p.appointment a where p.refundedAt is null and a.customer.id in :ids group by a.customer.id")
    List<Object[]> spentByCustomer(@Param("ids") java.util.Collection<UUID> ids);

    boolean existsByAppointmentId(UUID appointmentId);
    boolean existsByProviderReference(String providerReference);
    List<Payment> findByAppointmentId(UUID appointmentId);
    Optional<Payment> findFirstByAppointmentIdAndRefundedAtIsNullOrderByRecordedAtDesc(UUID appointmentId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.appointment.id = :appointmentId and p.refundedAt is null")
    java.math.BigDecimal sumForAppointment(@Param("appointmentId") UUID appointmentId);
}
