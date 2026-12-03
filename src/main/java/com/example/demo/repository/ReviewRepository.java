package com.example.demo.repository;

import com.example.demo.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByRating(Integer rating);
    List<Review> findByReviewerEmail(String email);

    // Task 3.5 — Mỗi lượt khám chỉ được đánh giá 1 lần
    Optional<Review> findByQueueId(UUID queueId);
}
