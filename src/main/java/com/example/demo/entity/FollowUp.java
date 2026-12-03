package com.example.demo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Hẹn tái khám (Task 3.6): bác sĩ tạo khi kết thúc ca khám, in phiếu hẹn cho bệnh nhân,
 * hệ thống tự động gửi email nhắc nhở trước ngày tái khám 3 ngày (cron 07:00 hằng ngày).
 */
@Entity
@Table(name = "follow_ups", indexes = {
        @Index(name = "idx_followup_date", columnList = "follow_up_date"),
        @Index(name = "idx_followup_doctor", columnList = "doctor_id"),
        @Index(name = "idx_followup_patient", columnList = "patient_id"),
        @Index(name = "idx_followup_record", columnList = "medical_record_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FollowUp {

    /** Vòng đời hẹn tái khám */
    public enum FollowUpStatus {
        SCHEDULED("Đã hẹn"),
        REMINDED("Đã nhắc"),
        COMPLETED("Đã tái khám"),
        CANCELLED("Đã hủy");

        private final String label;

        FollowUpStatus(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @Column(name = "follow_up_id", nullable = false, updatable = false, length = 36)
    private UUID followUpId;

    @Column(name = "medical_record_id", columnDefinition = "CHAR(36)")
    private UUID medicalRecordId;

    @Column(name = "patient_id", columnDefinition = "CHAR(36)", nullable = false)
    private UUID patientId;

    @Column(name = "doctor_id", columnDefinition = "CHAR(36)", nullable = false)
    private UUID doctorId;

    @Column(name = "follow_up_date", nullable = false)
    private LocalDate followUpDate;

    /** Lý do / lời dặn khi tái khám (vd: nhịn ăn 8 giờ trước khi xét nghiệm) */
    @Lob
    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    @Builder.Default
    private FollowUpStatus status = FollowUpStatus.SCHEDULED;

    /** Đã gửi email nhắc nhở hay chưa */
    @Column(name = "reminder_sent", nullable = false)
    @Builder.Default
    private Boolean reminderSent = false;

    @Column(name = "reminder_sent_at")
    private LocalDateTime reminderSentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (followUpId == null) {
            followUpId = UUID.randomUUID();
        }
    }
}
