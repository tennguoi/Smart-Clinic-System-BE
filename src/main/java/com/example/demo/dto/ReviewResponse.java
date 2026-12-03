package com.example.demo.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReviewResponse(
    Long id,
    Integer rating,
    String comment,
    String reviewerName,
    String reviewerEmail,
    LocalDateTime createdAt,
    // ===== Task 3.5: huy hiệu đánh giá xác thực + bác sĩ phụ trách =====
    Boolean verified,
    UUID doctorId,
    String doctorName
) {}
