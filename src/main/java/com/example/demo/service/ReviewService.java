// File: src/main/java/com/example/demo/service/ReviewService.java
package com.example.demo.service;

import com.example.demo.dto.ReviewSummary;
import com.example.demo.entity.Appointment;
import com.example.demo.entity.Queue;
import com.example.demo.entity.Review;
import com.example.demo.exception.ConflictException;
import com.example.demo.repository.AppointmentRepository;
import com.example.demo.repository.QueueRepository;
import com.example.demo.repository.ReviewRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;

import com.example.demo.dto.ReviewRequest;
import com.example.demo.dto.ReviewResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ReviewService {
    private final ReviewRepository reviewRepository;
    private final QueueRepository queueRepository;
    private final AppointmentRepository appointmentRepository;
    private final UserRepository userRepository;

    public ReviewService(ReviewRepository reviewRepository,
                         QueueRepository queueRepository,
                         AppointmentRepository appointmentRepository,
                         UserRepository userRepository) {
        this.reviewRepository = reviewRepository;
        this.queueRepository = queueRepository;
        this.appointmentRepository = appointmentRepository;
        this.userRepository = userRepository;
    }

    // Public methods - User không cần đăng nhập có thể submit review
    @Transactional
    public ReviewResponse createReview(ReviewRequest request) {
        // Validate rating
        if (request.rating() == null || request.rating() < 1 || request.rating() > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }

        // ===== Task 3.5: Xác thực đánh giá theo lượt khám (queue) =====
        UUID queueId = request.queueId();
        if (queueId == null && request.appointmentCode() != null && !request.appointmentCode().isBlank()) {
            // Người dùng không có queueId → tra qua mã lịch hẹn (thân thiện hơn)
            UUID appointmentId = appointmentRepository.findByAppointmentCode(request.appointmentCode().trim())
                    .map(Appointment::getAppointmentId)
                    .orElse(null);
            if (appointmentId != null) {
                queueId = queueRepository.findByAppointmentId(appointmentId).map(Queue::getQueueId).orElse(null);
            }
        }

        boolean verified = false;
        if (queueId != null) {
            // TC-3.5.2: mỗi lượt khám chỉ được đánh giá DUY NHẤT 1 lần
            if (reviewRepository.findByQueueId(queueId).isPresent()) {
                throw new ConflictException("Bạn đã đánh giá lượt khám này rồi");
            }
            Queue queue = queueRepository.findById(queueId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lượt khám"));

            // Chỉ xác thực khi lượt khám đã hoàn tất tại phòng khám
            if (queue.getStatus() != Queue.QueueStatus.Completed) {
                throw new IllegalArgumentException("Chỉ có thể đánh giá sau khi hoàn tất lượt khám");
            }

            verified = true;
        }

        Review review = new Review();
        review.setRating(request.rating());
        review.setComment(request.comment());
        review.setReviewerName(request.reviewerName());
        review.setReviewerEmail(request.reviewerEmail());

        if (verified) {
            Queue queue = queueRepository.findById(queueId).orElseThrow();
            review.setQueueId(queueId);
            review.setIsVerified(true);
            review.setPatientId(queue.getPatient() != null ? queue.getPatient().getPatientId() : null);
            review.setDoctorId(queue.getAssignedRoom() != null && queue.getAssignedRoom().getDoctor() != null
                    ? queue.getAssignedRoom().getDoctor().getUserId()
                    : null);
            if (review.getReviewerName() == null || review.getReviewerName().isBlank()) {
                review.setReviewerName(queue.getPatient() != null ? queue.getPatient().getFullName() : null);
            }
        } else {
            review.setIsVerified(false);
        }

        Review saved = reviewRepository.save(review);
        return toResponse(saved);
    }

    public List<ReviewResponse> getAllReviews() {
        return reviewRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public java.util.Map<String, Object> getReviewSummary() {
        List<Review> allReviews = reviewRepository.findAll();

        if (allReviews.isEmpty()) {
            return java.util.Map.of(
                    "reviews", java.util.Collections.emptyList(),
                    "averageRating", 0.0,
                    "totalReviews", 0);
        }

        double avgRating = allReviews.stream()
                .mapToInt(Review::getRating)
                .average()
                .orElse(0.0);

        List<ReviewResponse> reviewResponses = allReviews.stream()
                .sorted((r1, r2) -> r2.getCreatedAt().compareTo(r1.getCreatedAt()))
                .limit(20)
                .map(this::toResponse)
                .collect(Collectors.toList());

        return java.util.Map.of(
                "reviews", reviewResponses,
                "averageRating", Math.round(avgRating * 10.0) / 10.0,
                "totalReviews", allReviews.size());
    }

    public ReviewResponse getReviewById(Long id) {
        Review review = reviewRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Review not found with id: " + id));
        return toResponse(review);
    }

    public List<ReviewResponse> getReviewsByRating(Integer rating) {
        return reviewRepository.findByRating(rating).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // Admin method - Xóa review nếu cần
    @Transactional
    public void deleteReview(Long id) {
        if (!reviewRepository.existsById(id)) {
            throw new IllegalArgumentException("Review not found with id: " + id);
        }
        reviewRepository.deleteById(id);
    }

    @Transactional
    public ReviewResponse updateReview(Long id, ReviewRequest request) {
        // Validate rating
        if (request.rating() == null || request.rating() < 1 || request.rating() > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }

        // Tìm review cần update
        Review review = reviewRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Review not found with id: " + id));

        // Cập nhật thông tin
        review.setRating(request.rating());
        review.setComment(request.comment());
        review.setReviewerName(request.reviewerName());
        review.setReviewerEmail(request.reviewerEmail());

        Review updated = reviewRepository.save(review);
        return toResponse(updated);
    }

    private ReviewResponse toResponse(Review review) {
        String doctorName = null;
        if (review.getDoctorId() != null) {
            doctorName = userRepository.findById(review.getDoctorId())
                    .map(u -> u.getFullName())
                    .orElse(null);
        }
        return new ReviewResponse(
                review.getId(),
                review.getRating(),
                review.getComment(),
                review.getReviewerName(),
                review.getReviewerEmail(),
                review.getCreatedAt(),
                Boolean.TRUE.equals(review.getIsVerified()),
                review.getDoctorId(),
                doctorName);
    }
}
