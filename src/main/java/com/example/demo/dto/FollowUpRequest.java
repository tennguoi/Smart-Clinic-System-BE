package com.example.demo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Request tạo hẹn tái khám (Task 3.6).
 * Cần recordId (hoặc queueId) + ngày tái khám tương lai.
 */
public record FollowUpRequest(
        UUID recordId,
        UUID queueId,

        @NotNull(message = "Ngày tái khám không được để trống")
        LocalDate followUpDate,

        @Size(max = 2000, message = "Lời dặn tối đa 2000 ký tự")
        String reason
) {
}
