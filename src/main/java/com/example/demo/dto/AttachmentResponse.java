package com.example.demo.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record AttachmentResponse(
        UUID attachmentId,
        UUID orderId,
        String fileUrl,
        String fileName,
        String fileType,
        Long fileSize,
        String uploadedByName,
        LocalDateTime uploadedAt
) {
}
