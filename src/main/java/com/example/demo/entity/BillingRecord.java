// src/main/java/com/example/demo/entity/BillingRecord.java
package com.example.demo.entity;

import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "BILLING_RECORDS")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BillingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "bill_id")
    private UUID billId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "users_id", nullable = false)
    private User users;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private MedicalRecord medicalRecord;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "final_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal finalAmount = BigDecimal.ZERO;

    @Column(name = "amount_paid", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false)
    private PaymentStatus paymentStatus = PaymentStatus.Pending;

    /**
     * Task 3.7 — Vòng đời hóa đơn: DRAFT (tự tích lũy charge từ chỉ định)
     * → CONFIRMED (lễ tân chốt tiền) → PAID (thu đủ tiền, đồng bộ paymentStatus).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_stage", length = 20, nullable = false)
    @Builder.Default
    private InvoiceStage invoiceStage = InvoiceStage.DRAFT;

    /** Chế độ giai đoạn hóa đơn (Task 3.7) */
    public enum InvoiceStage {
        DRAFT, CONFIRMED, PAID
    }

    // ==================== BHYT (Task 3.7) ====================

    /** Có áp dụng bảo hiểm y tế hay không */
    @Column(name = "insurance_applied")
    private Boolean insuranceApplied = false;

    /** Mã thẻ BHYT khi áp dụng */
    @Column(name = "insurance_number", length = 30)
    private String insuranceNumber;

    /** Tỷ lệ BHYT chi trả (%) — vd 80 */
    @Column(name = "insurance_coverage", precision = 5, scale = 2)
    private BigDecimal insuranceCoverage = BigDecimal.ZERO;

    /** Số tiền bệnh nhân thực trả = finalAmount − (finalAmount × coverage%) */
    @Column(name = "patient_copay_amount", precision = 10, scale = 2)
    private BigDecimal patientCopayAmount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @OneToMany(mappedBy = "billingRecord", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BillingDetail> details = new ArrayList<>();
}