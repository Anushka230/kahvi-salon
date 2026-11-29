package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID>, JpaSpecificationExecutor<Appointment> {

    
    @EntityGraph(attributePaths = {"customer", "service", "staff"})
    org.springframework.data.domain.Page<Appointment> findAll(
            org.springframework.data.jpa.domain.Specification<Appointment> spec,
            org.springframework.data.domain.Pageable pageable);

    Optional<Appointment> findByReferenceNumber(String referenceNumber);
    Optional<Appointment> findByCheckoutSessionId(String checkoutSessionId);

    /** Online-card bookings that were never paid within the hold window. */
    @Query("""
        select a from Appointment a
        where a.status = com.kahvi.salon.entity.AppointmentStatus.PENDING
          and a.paymentMethod = com.kahvi.salon.entity.PaymentMethod.ONLINE_CARD
          and a.paymentStatus = com.kahvi.salon.entity.PaymentStatus.UNPAID
          and a.createdAt < :cutoff""")
    List<Appointment> findStaleOnlineHolds(@Param("cutoff") Instant cutoff);
    boolean existsByReferenceNumber(String referenceNumber);
    boolean existsByServiceId(UUID serviceId);
    boolean existsByStaffId(UUID staffId);

    /** Active appointments of a specialist whose blocked window overlaps [from, to). */
    @Query("""
        select a from Appointment a
        where a.staff.id = :staffId and a.status in ('PENDING','CONFIRMED')
          and a.startAt < :to and a.blockedUntil > :from
        order by a.startAt""")
    List<Appointment> findActiveOverlapping(@Param("staffId") UUID staffId, @Param("from") Instant from, @Param("to") Instant to);

    List<Appointment> findByCustomerIdOrderByStartAtDesc(UUID customerId);

    @EntityGraph(attributePaths = {"customer", "service", "staff"})
    List<Appointment> findByCustomerEmailIgnoreCaseAndCustomerPhoneOrderByStartAtDesc(String email, String phone);

    @EntityGraph(attributePaths = {"customer", "service", "staff"})
    List<Appointment> findByStaffIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(UUID staffId, Instant from, Instant to);

    @EntityGraph(attributePaths = {"customer", "service", "staff"})
    List<Appointment> findByStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAt(Instant from, Instant to);

    @Query("select a.customer.id, count(a), max(a.startAt) from Appointment a where a.customer.id in :ids group by a.customer.id")
    List<Object[]> statsForCustomers(@Param("ids") Collection<UUID> ids);

    @Query("select a.customer.id, min(a.startAt) from Appointment a where a.customer.id in :ids group by a.customer.id")
    List<Object[]> firstAppointmentForCustomers(@Param("ids") Collection<UUID> ids);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
    long countByStatus(AppointmentStatus status);
    long countByStartAtGreaterThanEqualAndStartAtLessThan(Instant from, Instant to);
    long countByStatusInAndStartAtGreaterThanEqual(Collection<AppointmentStatus> statuses, Instant from);

    @Query("""
        select a from Appointment a
        where a.status = 'CONFIRMED' and a.startAt > :from and a.startAt <= :to""")
    List<Appointment> findConfirmedStartingBetween(@Param("from") Instant from, @Param("to") Instant to);
}
