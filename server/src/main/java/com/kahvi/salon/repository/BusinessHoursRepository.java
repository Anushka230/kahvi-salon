package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface BusinessHoursRepository extends JpaRepository<BusinessHours, UUID> {

    Optional<BusinessHours> findByDayOfWeek(int dayOfWeek);
    List<BusinessHours> findAllByOrderByDayOfWeekAsc();
}
