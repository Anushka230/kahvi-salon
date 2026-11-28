package com.kahvi.salon.service;

import com.kahvi.salon.dto.ReviewRequest;
import com.kahvi.salon.dto.ReviewResponse;

import java.util.List;
import java.util.UUID;

public interface ReviewService {
    List<ReviewResponse> listPublished();
    List<ReviewResponse> listAll();
    ReviewResponse create(ReviewRequest request);
    ReviewResponse update(UUID id, ReviewRequest request);
    void delete(UUID id);
}
