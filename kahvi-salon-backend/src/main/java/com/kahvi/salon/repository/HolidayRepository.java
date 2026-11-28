package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

    boolean existsByDate(LocalDate date);
    boolean existsByDateAndIdNot(LocalDate date, UUID id);
    List<Holiday> findByDateGreaterThanEqualOrderByDateAsc(LocalDate from);
    List<Holiday> findAllByOrderByDateAsc();
}
