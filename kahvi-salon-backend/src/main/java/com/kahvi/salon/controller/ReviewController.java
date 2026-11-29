package com.kahvi.salon.controller;

import com.kahvi.salon.dto.ReviewRequest;
import com.kahvi.salon.dto.ReviewResponse;
import com.kahvi.salon.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Reviews")
public class ReviewController {

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/api/reviews")
    @Operation(summary = "Published customer reviews (entered by the owner)")
    public List<ReviewResponse> published() { return reviews.listPublished(); }

    @GetMapping("/api/admin/reviews")
    public List<ReviewResponse> all() { return reviews.listAll(); }

    @PostMapping("/api/admin/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@Valid @RequestBody ReviewRequest request) { return reviews.create(request); }

    @PutMapping("/api/admin/reviews/{id}")
    public ReviewResponse update(@PathVariable UUID id, @Valid @RequestBody ReviewRequest request) { return reviews.update(id, request); }

    @DeleteMapping("/api/admin/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { reviews.delete(id); }
}
