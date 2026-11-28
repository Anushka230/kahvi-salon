package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.ReviewRequest;
import com.kahvi.salon.dto.ReviewResponse;
import com.kahvi.salon.entity.Review;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.repository.ReviewRepository;
import com.kahvi.salon.service.ReviewService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository repo;

    public ReviewServiceImpl(ReviewRepository repo) {
        this.repo = repo;
    }

    @Override
    public List<ReviewResponse> listPublished() {
        return repo.findByPublishedTrueOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Override
    public List<ReviewResponse> listAll() {
        return repo.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Override @Transactional
    public ReviewResponse create(ReviewRequest r) {
        Review review = new Review();
        apply(review, r);
        return toResponse(repo.save(review));
    }

    @Override @Transactional
    public ReviewResponse update(UUID id, ReviewRequest r) {
        Review review = repo.findById(id).orElseThrow(() -> new NotFoundException("Review not found"));
        apply(review, r);
        return toResponse(repo.save(review));
    }

    @Override @Transactional
    public void delete(UUID id) {
        if (!repo.existsById(id)) throw new NotFoundException("Review not found");
        repo.deleteById(id);
    }

    private void apply(Review review, ReviewRequest r) {
        review.setAuthorName(r.authorName().trim());
        review.setRating(r.rating());
        review.setText(r.text().trim());
        review.setSource(r.source() == null || r.source().isBlank() ? null : r.source().trim());
        review.setPublished(r.published());
    }

    private ReviewResponse toResponse(Review v) {
        return new ReviewResponse(v.getId(), v.getAuthorName(), v.getRating(), v.getText(), v.getSource(), v.isPublished(), v.getCreatedAt());
    }
}
