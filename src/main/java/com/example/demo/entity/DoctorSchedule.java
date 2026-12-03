package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Ca trực / khung giờ làm việc định kỳ hàng tuần của bác sĩ.
 */
@Entity
@Table(name = "doctor_schedules", indexes = {
        @Index(name = "idx_schedule_doctor", columnList = "doctor_id"),
        @Index(name = "idx_schedule_dow", columnList = "day_of_week")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "schedule_id", nullable = false, updatable = false)
    private UUID scheduleId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private User doctor;

    /** 1 = Thứ Hai ... 7 = Chủ Nhật (theo DayOfWeek.getValue()) */
    @Column(name = "day_of_week", nullable = false)
    private Integer dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    /** Thời lượng mỗi khung giờ (phút), ví dụ 30 */
    @Column(name = "slot_duration", nullable = false)
    @Builder.Default
    private Integer slotDuration = 30;

    /** Số bệnh nhân tối đa cho mỗi khung giờ */
    @Column(name = "max_patients", nullable = false)
    @Builder.Default
    private Integer maxPatients = 1;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean matches(LocalDateTime dateTime) {
        if (dateTime == null || dayOfWeek == null || startTime == null || endTime == null) {
            return false;
        }
        DayOfWeek dow = dateTime.getDayOfWeek();
        LocalTime t = dateTime.toLocalTime();
        return dow.getValue() == dayOfWeek
                && !t.isBefore(startTime)
                && t.isBefore(endTime);
    }
}
