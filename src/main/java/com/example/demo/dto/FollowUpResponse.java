package com.example.demo.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record FollowUpResponse(
        UUID followUpId,
        UUID medicalRecordId,
        UUID patientId,
        String patientName,
        String patientPhone,
        UUID doctorId,
        String doctorName,
        LocalDate followUpDate,
        String reason,
        String status,
        String statusLabel,
        Boolean reminderSent,
        LocalDateTime createdAt
) {
}
