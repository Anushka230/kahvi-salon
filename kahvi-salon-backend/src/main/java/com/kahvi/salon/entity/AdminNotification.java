package com.kahvi.salon.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "admin_notifications")
@Getter @Setter @NoArgsConstructor
public class AdminNotification {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false) private String type;
    @Column(nullable = false) private String message;
    @Column(name = "appointment_id") private UUID appointmentId;
    @Column(name = "reference_number") private String referenceNumber;
    @Column(name = "is_read", nullable = false) private boolean read;
    @Column(name = "dedupe_key", nullable = false, updatable = false) private String dedupeKey;
    @CreationTimestamp @Column(name = "created_at", updatable = false) private Instant createdAt;
}
