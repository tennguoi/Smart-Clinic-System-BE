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

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Nhật ký kiểm toán (Audit Trail) — tự động ghi lại mọi thao tác thêm/sửa/xóa
 * trên các thực thể quan trọng (Bệnh án, Đơn thuốc, Hóa đơn, Lịch hẹn, Hàng chờ...).
 *
 * Được ghi tự động bởi {@link com.example.demo.config.audit.AuditEntityListener}
 * gắn trên từng entity thông qua @EntityListeners.
 */
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_entity", columnList = "entity_type,entity_id"),
        @Index(name = "idx_audit_performed_at", columnList = "created_at"),
        @Index(name = "idx_audit_performed_by", columnList = "performed_by")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    /** Loại hành động ghi log */
    public enum AuditAction {
        CREATE, UPDATE, DELETE, RESTORE
    }

    @Id
    @Column(name = "audit_id", nullable = false, updatable = false, length = 36)
    private UUID auditId;

    /** Tên thực thể bị tác động, vd: MEDICAL_RECORD, PRESCRIPTION, INVOICE, APPOINTMENT */
    @Column(name = "entity_type", length = 60, nullable = false)
    private String entityType;

    /** Khóa chính của bản ghi bị tác động (dạng chuỗi UUID) */
    @Column(name = "entity_id", length = 36, nullable = false)
    private String entityId;

    /** Nhãn hiển thị thân thiện của bản ghi (vd: tên bệnh nhân, mã hóa đơn) */
    @Column(name = "entity_label", length = 255)
    private String entityLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", length = 20, nullable = false)
    private AuditAction action;

    /** UUID người thực hiện (null nếu thao tác hệ thống) */
    @Column(name = "performed_by", length = 36)
    private UUID performedBy;

    /** Tên hiển thị của người thực hiện (denormalize để tra cứu nhanh) */
    @Column(name = "performer_name", length = 150)
    private String performerName;

    /** Email của người thực hiện */
    @Column(name = "performer_email", length = 150)
    private String performerEmail;

    /** Snapshot JSON trước khi thay đổi (null với CREATE) */
    @Lob
    @Column(name = "old_value", columnDefinition = "TEXT")
    private String oldValue;

    /** Snapshot JSON sau khi thay đổi (null với DELETE) */
    @Lob
    @Column(name = "new_value", columnDefinition = "TEXT")
    private String newValue;

    /** Địa chỉ IP của client thực hiện (nếu xác định được) */
    @Column(name = "client_ip", length = 60)
    private String clientIp;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (auditId == null) {
            auditId = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
