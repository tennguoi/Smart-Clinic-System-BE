package com.example.demo.entity;

import com.example.demo.config.audit.AuditEntityListener;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Chỉ định Cận lâm sàng (CLS) — xét nghiệm, chụp chiếu (Task 3.3).
 *
 * Mỗi chỉ định gắn với một hồ sơ bệnh án (medical_records) và một dịch vụ (SERVICES).
 * Khi tạo chỉ định, hệ thống TỰ ĐỘNG sinh chi phí vào hóa đơn nháp của bệnh nhân (Task 3.7).
 */
@Entity
@EntityListeners(AuditEntityListener.class)
@Table(name = "clinical_orders", indexes = {
        @Index(name = "idx_clinical_order_record", columnList = "record_id"),
        @Index(name = "idx_clinical_order_queue", columnList = "queue_id"),
        @Index(name = "idx_clinical_order_status", columnList = "status")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClinicalOrder {

    /** Loại chỉ định */
    public enum OrderType {
        LAB("Xét nghiệm"),
        IMAGING("Chụp chiếu");

        private final String label;

        OrderType(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** Vòng đời chỉ định: đã chỉ định → đang thực hiện → có kết quả */
    public enum OrderStatus {
        ORDERED("Đã chỉ định"),
        IN_PROGRESS("Đang thực hiện"),
        DONE("Có kết quả");

        private final String label;

        OrderStatus(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @Column(name = "order_id", nullable = false, updatable = false, length = 36)
    private UUID orderId;

    /** Hồ sơ bệnh án chứa chỉ định */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id", nullable = false)
    private MedicalRecord medicalRecord;

    /** Lượt khám liên quan (phân tích thống kê, không bắt buộc ràng buộc FK) */
    @Column(name = "queue_id", columnDefinition = "CHAR(36)")
    private UUID queueId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", length = 20, nullable = false)
    @Builder.Default
    private OrderType orderType = OrderType.LAB;

    /** Dịch vụ được chỉ định (xác định giá tiền) */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private Service service;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    @Builder.Default
    private OrderStatus status = OrderStatus.ORDERED;

    /** Kết quả mô tả (nếu không đính kèm file) */
    @Column(name = "result_text", columnDefinition = "TEXT")
    private String resultText;

    /** Số lượng chỉ định (mặc định 1) */
    @Column(name = "quantity", nullable = false)
    @Builder.Default
    private Integer quantity = 1;

    /** Bác sĩ chỉ định */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ordered_by")
    private User orderedBy;

    /** Người thực hiện / nhập kết quả */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performed_by")
    private User performedBy;

    @Column(name = "performed_at")
    private LocalDateTime performedAt;

    /** Ghi chú của bác sĩ khi chỉ định */
    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (orderId == null) {
            orderId = UUID.randomUUID();
        }
    }
}
