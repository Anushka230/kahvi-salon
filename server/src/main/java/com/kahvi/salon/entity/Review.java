package com.kahvi.salon.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "reviews")
@Getter @Setter @NoArgsConstructor
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "author_name", nullable = false) private String authorName;
    @Column(nullable = false) private int rating;
    @Column(name = "review_text", nullable = false) private String text;
    private String source;
    @Column(nullable = false) private boolean published = true;
    @CreationTimestamp @Column(name = "created_at", updatable = false) private Instant createdAt;
}
