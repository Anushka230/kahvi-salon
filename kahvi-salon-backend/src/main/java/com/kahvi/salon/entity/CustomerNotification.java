package com.kahvi.salon.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** A message shown in the customer's account (separate from SMS, which needs consent). */
@Entity @Table(name = "customer_notifications")
@Getter @Setter @NoArgsConstructor
public class CustomerNotification {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "appointment_id")
    private Appointment appointment;
    @Column(nullable = false) private String type;
    @Column(nullable = false) private String message;
    @Column(name = "dedupe_key", nullable = false, updatable = false) private String dedupeKey;
    @CreationTimestamp @Column(name = "created_at", updatable = false) private Instant createdAt;
}
