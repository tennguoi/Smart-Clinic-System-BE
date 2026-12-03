package com.example.demo.dto.appointment;

import java.time.LocalDateTime;
import java.util.UUID;

public record AppointmentHistoryResponse(
        UUID historyId,
        String oldStatus,
        String newStatus,
        String action,
        String oldValue,
        String newValue,
        String changedByName,
        LocalDateTime changedAt,
        String note
) {
}
