package com.kahvi.salon.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity @Table(name = "payments")
@Getter @Setter @NoArgsConstructor
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "appointment_id") private Appointment appointment;
    @Column(nullable = false) private BigDecimal amount;
    @Column(nullable = false) private String method = "IN_STORE";
    @CreationTimestamp @Column(name = "recorded_at", updatable = false) private Instant recordedAt;
    @Column(name = "recorded_by") private String recordedBy;
    @Column(name = "provider_reference") private String providerReference;
    @Column(nullable = false) private String currency = "USD";
    @Column(name = "refunded_at") private Instant refundedAt;
}
