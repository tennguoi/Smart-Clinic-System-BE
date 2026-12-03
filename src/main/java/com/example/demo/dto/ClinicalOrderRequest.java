package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request tạo chỉ định cận lâm sàng (Task 3.3).
 * Cần recordId (hoặc queueId — hệ thống tự lấy hồ sơ của lượt khám) + serviceId.
 */
public record ClinicalOrderRequest(
        UUID recordId,
        UUID queueId,

        @NotNull(message = "serviceId không được để trống")
        String serviceId,

        /** LAB hoặc IMAGING — null mặc định LAB */
        String orderType,

        Integer quantity,

        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String note,

        /** Kết quả dạng text (tùy chọn, nhập ngay khi tạo) */
        @Size(max = 5000, message = "Kết quả tối đa 5000 ký tự")
        String resultText
) {
}
