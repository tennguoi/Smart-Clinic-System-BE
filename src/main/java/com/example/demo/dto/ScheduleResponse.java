package com.example.demo.dto;

import java.time.LocalTime;
import java.util.UUID;

public record ScheduleResponse(
        UUID scheduleId,
        UUID doctorId,
        String doctorName,
        Integer dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        Integer slotDuration,
        Integer maxPatients,
        Boolean isActive
) {
}
