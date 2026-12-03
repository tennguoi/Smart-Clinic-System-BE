package com.example.demo.dto;

import java.time.LocalTime;
import java.util.UUID;

public record TimeSlotResponse(
        UUID slotId,
        LocalTime startTime,
        LocalTime endTime,
        String status,
        Long version
) {
}
