package com.example.demo.entity;

import com.example.demo.config.audit.AuditEntityListener;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@EntityListeners(AuditEntityListener.class)
@Table(name = "medical_records", indexes = {
        @Index(name = "idx_record_queue", columnList = "queue_id"),
        @Index(name = "idx_record_icd", columnList = "icd10_code")
})
@SQLRestriction("is_deleted = false")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MedicalRecord {
    @Id
    @Column(name = "record_id", nullable = false, updatable = false)
    private UUID recordId;

    // ✅ QUAN HỆ VỚI PATIENT (bảng patients)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", referencedColumnName = "patient_id")
    private Patient patient;

    @Column(name = "patient_name", length = 255)
    private String patientName;

    // ✅ QUAN HỆ VỚI DOCTOR (bảng users)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", referencedColumnName = "user_id", nullable = false)
    private User doctor;

    // ===== Nội dung lâm sàng =====
    @Column(name = "chief_complaint", columnDefinition = "TEXT")
    private String chiefComplaint; // Lý do vào viện

    @Column(name = "history", columnDefinition = "TEXT")
    private String history; // Bệnh sử

    @Column(name = "physical_exam", columnDefinition = "TEXT")
    private String physicalExam; // Khám thực thể

    @Column(name = "diagnosis", columnDefinition = "TEXT")
    private String diagnosis;

    @Column(name = "icd10_code", length = 20)
    private String icd10Code;

    @Column(name = "icd10_name", length = 255)
    private String icd10Name;

    @Column(name = "conclusion", columnDefinition = "TEXT")
    private String conclusion; // Kết luận

    @Column(name = "follow_up_date")
    private LocalDate followUpDate; // Hẹn tái khám

    @Column(name = "treatment_notes", columnDefinition = "TEXT")
    private String treatmentNotes;

    // ===== Sinh hiệu (Vital Signs) =====
    @Column(name = "temperature")
    private Double temperature; // °C

    @Column(name = "bp_systolic")
    private Integer bpSystolic;

    @Column(name = "bp_diastolic")
    private Integer bpDiastolic;

    @Column(name = "heart_rate")
    private Integer heartRate;

    @Column(name = "respiratory_rate")
    private Integer respiratoryRate;

    @Column(name = "weight")
    private Double weight; // kg

    @Column(name = "height")
    private Double height; // cm

    @Column(name = "bmi")
    private Double bmi;

    @Column(name = "spo2")
    private Integer spo2;

    // ===== Trạng thái hồ sơ (DRAFT → SIGNED → LOCKED) =====
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    @Builder.Default
    private RecordStatus status = RecordStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "signed_by")
    private User signedBy;

    @Column(name = "signed_at")
    private LocalDateTime signedAt;

    @Column(name = "signature_hash", length = 255)
    private String signatureHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // ✅ LIÊN KẾT VỚI LƯỢT KHÁM (QUEUE)
    @Column(name = "queue_id", columnDefinition = "CHAR(36)")
    private UUID queueId;

    // ===== Soft-delete =====
    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    private Boolean isDeleted = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "deleted_by", columnDefinition = "CHAR(36)")
    private UUID deletedBy;

    public enum RecordStatus {
        DRAFT, SIGNED, LOCKED
    }

    @PrePersist
    public void prePersist() {
        if (recordId == null)
            recordId = UUID.randomUUID();
        if (createdAt == null)
            createdAt = LocalDateTime.now();
        if (status == null)
            status = RecordStatus.DRAFT;
        if (isDeleted == null)
            isDeleted = false;
        computeBmi();
    }

    @PreUpdate
    public void preUpdate() {
        computeBmi();
    }

    public void computeBmi() {
        if (weight != null && height != null && height > 0) {
            double h = height / 100.0;
            double raw = weight / (h * h);
            this.bmi = Math.round(raw * 10.0) / 10.0; // làm tròn 1 chữ số thập phân
        } else {
            this.bmi = null;
        }
    }

    public boolean isEditable() {
        return status == null || status == RecordStatus.DRAFT;
    }
}
