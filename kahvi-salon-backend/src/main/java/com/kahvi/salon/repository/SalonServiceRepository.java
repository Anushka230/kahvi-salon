package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface SalonServiceRepository extends JpaRepository<SalonService, UUID> {

    List<SalonService> findByActiveTrueOrderByCategory_SortOrderAscSortOrderAscNameAsc();
    List<SalonService> findAllByOrderByCategory_SortOrderAscSortOrderAscNameAsc();
    boolean existsByCategoryId(UUID categoryId);
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
}
