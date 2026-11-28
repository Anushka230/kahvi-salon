package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @Query("select coalesce(sum(p.amount), 0) from Payment p")
    java.math.BigDecimal totalRevenue();
    boolean existsByAppointmentId(UUID appointmentId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.appointment.id = :appointmentId")
    java.math.BigDecimal sumForAppointment(@Param("appointmentId") UUID appointmentId);
}
