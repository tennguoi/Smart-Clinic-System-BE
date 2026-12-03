package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record ClinicalOrderResponse(
        UUID orderId,
        UUID recordId,
        UUID queueId,
        String orderType,
        String orderTypeLabel,
        String serviceId,
        String serviceName,
        String serviceCategory,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal totalPrice,
        String status,
        String statusLabel,
        String resultText,
        String note,
        UUID orderedById,
        String orderedByName,
        String performedByName,
        LocalDateTime performedAt,
        LocalDateTime createdAt,
        List<AttachmentResponse> attachments
) {
}
