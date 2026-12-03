package com.example.demo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;
import java.util.UUID;

public record ScheduleRequest(
        UUID doctorId,

        @NotNull(message = "Thứ trong tuần không được để trống")
        @Min(value = 1, message = "Thứ trong tuần từ 1 (Thứ Hai) đến 7 (Chủ Nhật)")
        @Max(value = 7, message = "Thứ trong tuần từ 1 (Thứ Hai) đến 7 (Chủ Nhật)")
        Integer dayOfWeek,

        @NotNull(message = "Giờ bắt đầu không được để trống")
        LocalTime startTime,

        @NotNull(message = "Giờ kết thúc không được để trống")
        LocalTime endTime,

        @Min(value = 5, message = "Thời lượng mỗi khung giờ tối thiểu 5 phút")
        Integer slotDuration,

        @Min(value = 1, message = "Số bệnh nhân tối thiểu là 1")
        Integer maxPatients,

        Boolean isActive
) {
}
