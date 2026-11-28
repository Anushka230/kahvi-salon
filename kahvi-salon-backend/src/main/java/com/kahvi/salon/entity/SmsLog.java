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

@Entity @Table(name = "sms_logs")
@Getter @Setter @NoArgsConstructor
public class SmsLog {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "appointment_id") private Appointment appointment;
    @Column(nullable = false) private String recipient;
    @Enumerated(EnumType.STRING) @Column(name = "message_type", nullable = false) private SmsMessageType messageType;
    @Column(nullable = false) private String body;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private SmsStatus status = SmsStatus.PENDING;
    private String provider;
    @Column(name = "provider_reference") private String providerReference;
    @Column(name = "error_details") private String errorDetails;
    @Column(nullable = false) private int attempts;
    @Column(name = "next_retry_at") private Instant nextRetryAt;
    @Column(name = "dedupe_key", nullable = false, updatable = false) private String dedupeKey;
    @CreationTimestamp @Column(name = "created_at", updatable = false) private Instant createdAt;
    @Column(name = "sent_at") private Instant sentAt;
}
