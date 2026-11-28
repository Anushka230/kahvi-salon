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

@Entity @Table(name = "gallery_photos")
@Getter @Setter @NoArgsConstructor
public class GalleryPhoto {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private GalleryCategory category;
    private String title;
    @Column(name = "image_url", nullable = false) private String imageUrl;
    @Column(name = "sort_order", nullable = false) private int sortOrder;
    @CreationTimestamp @Column(name = "created_at", updatable = false) private Instant createdAt;
}
