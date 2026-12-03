package com.example.demo.controller.common;

import com.example.demo.dto.TimeSlotResponse;
import com.example.demo.service.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * API công khai lấy khung giờ khám còn trống của bác sĩ.
 */
@RestController
@RequestMapping("/api/public/doctors")
@RequiredArgsConstructor
public class PublicScheduleController {

    private final ScheduleService scheduleService;

    @GetMapping("/{doctorId}/available-slots")
    public ResponseEntity<List<TimeSlotResponse>> availableSlots(
            @PathVariable UUID doctorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(scheduleService.getAvailableSlots(doctorId, date));
    }
}
