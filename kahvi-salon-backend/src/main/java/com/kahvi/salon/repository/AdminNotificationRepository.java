package com.kahvi.salon.repository;

import com.kahvi.salon.entity.AdminNotification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, UUID> {
    boolean existsByDedupeKey(String dedupeKey);
    List<AdminNotification> findAllByOrderByCreatedAtDesc(Pageable pageable);
    long countByReadFalse();

    @Modifying
    @Query("update AdminNotification n set n.read = true where n.read = false")
    int markAllRead();
}
