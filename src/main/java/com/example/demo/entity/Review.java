// File: src/main/java/com/example/demo/entity/Review.java
package com.example.demo.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;


@Entity

@Table(name = "reviews")
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Min(1) @Max(5)
    private Integer rating;

    @Lob
    private String comment;

    private String reviewerName;
    private String reviewerEmail;

    // ===== Task 3.5: Liên kết đánh giá với bệnh nhân + bác sĩ + lượt khám thực tế =====

    /** Bệnh nhân của lượt khám (null với đánh giá ẩn danh) */
    @Column(name = "patient_id", columnDefinition = "CHAR(36)")
    private UUID patientId;

    /** Bác sĩ phụ trách lượt khám */
    @Column(name = "doctor_id", columnDefinition = "CHAR(36)")
    private UUID doctorId;

    /**
     * Lượt khám (queue) được đánh giá — UNIQUE: mỗi lượt khám chỉ được đánh giá 1 lần.
     */
    @Column(name = "queue_id", columnDefinition = "CHAR(36)", unique = true)
    private UUID queueId;

    /** Đánh giá có xác thực (gắn lượt khám hoàn tất tại phòng khám) hay không */
    @Column(name = "is_verified", nullable = false)
    private Boolean isVerified = false;

    @CreationTimestamp
    private LocalDateTime createdAt;

    // Constructors
    public Review() {}

    // Getters & Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public String getReviewerName() { return reviewerName; }
    public void setReviewerName(String reviewerName) { this.reviewerName = reviewerName; }

    public String getReviewerEmail() { return reviewerEmail; }
    public void setReviewerEmail(String reviewerEmail) { this.reviewerEmail = reviewerEmail; }

    public UUID getPatientId() { return patientId; }
    public void setPatientId(UUID patientId) { this.patientId = patientId; }

    public UUID getDoctorId() { return doctorId; }
    public void setDoctorId(UUID doctorId) { this.doctorId = doctorId; }

    public UUID getQueueId() { return queueId; }
    public void setQueueId(UUID queueId) { this.queueId = queueId; }

    public Boolean getIsVerified() { return isVerified; }
    public void setIsVerified(Boolean isVerified) { this.isVerified = isVerified; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
