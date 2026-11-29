package com.kahvi.salon.repository;

import com.kahvi.salon.entity.CustomerNotification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CustomerNotificationRepository extends JpaRepository<CustomerNotification, UUID> {
    boolean existsByDedupeKey(String dedupeKey);

    @Query("""
        select n from CustomerNotification n join fetch n.appointment a join a.customer c
        where lower(c.email) = lower(:email) and c.phone = :phone
        order by n.createdAt desc""")
    List<CustomerNotification> forCustomer(@Param("email") String email, @Param("phone") String phone, Pageable page);
}
