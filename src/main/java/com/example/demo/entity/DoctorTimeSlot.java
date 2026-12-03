package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Khung giờ khám cụ thể sinh ra từ DoctorSchedule cho một ngày nhất định.
 * Chống overbooking bằng:
 *  - UniqueConstraint (doctor_id, slot_date, start_time) ở tầng DB.
 *  - @Version (Optimistic Lock) khi cập nhật trạng thái slot.
 *  - Unique constraint time_slot_id trên bảng appointments.
 */
@Entity
@Table(name = "doctor_time_slots", uniqueConstraints = {
        @UniqueConstraint(name = "uq_doctor_slot", columnNames = {"doctor_id", "slot_date", "start_time"})
}, indexes = {
        @Index(name = "idx_slot_doctor_date", columnList = "doctor_id, slot_date")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorTimeSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "slot_id", nullable = false, updatable = false)
    private UUID slotId;

    @Version
    @Column(name = "version")
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private User doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private DoctorSchedule schedule;

    @Column(name = "slot_date", nullable = false)
    private LocalDate slotDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private SlotStatus status = SlotStatus.AVAILABLE;

    @Column(name = "max_patients", nullable = false)
    @Builder.Default
    private Integer maxPatients = 1;

    @Column(name = "booked_count", nullable = false)
    @Builder.Default
    private Integer bookedCount = 0;

    public enum SlotStatus {
        AVAILABLE, BOOKED, BLOCKED
    }
}
