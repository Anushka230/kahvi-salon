package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface StaffRepository extends JpaRepository<Staff, UUID> {

    List<Staff> findByActiveTrueOrderByFullNameAsc();
    List<Staff> findAllByOrderByFullNameAsc();

    /** Row lock used to serialise concurrent bookings for the same specialist. */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Staff s where s.id = :id")
    Optional<Staff> lockById(@Param("id") UUID id);
}
