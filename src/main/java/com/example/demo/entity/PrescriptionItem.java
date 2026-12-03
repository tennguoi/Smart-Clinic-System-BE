package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Một dòng thuốc trong đơn (kê đơn có cấu trúc — Task 2.7).
 */
@Entity
@Table(name = "prescription_items", indexes = {
        @Index(name = "idx_item_prescription", columnList = "prescription_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrescriptionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "item_id", nullable = false, updatable = false)
    private UUID itemId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medicine_id")
    private Medicine medicine; // nullable cho phép gõ tay

    @Column(name = "medicine_name", nullable = false, length = 255)
    private String medicineName;

    @Column(name = "unit", length = 50)
    private String unit;

    @Column(name = "dosage", length = 255)
    private String dosage; // Liều chi tiết dạng text (vd "1 viên/lần")

    @Column(name = "frequency", length = 100)
    private String frequency; // Tần suất (vd "2 lần/ngày")

    @Column(name = "route", length = 100)
    private String route; // Đường dùng (uống, tiêm...)

    @Column(name = "morning_dose")
    private Integer morningDose;

    @Column(name = "noon_dose")
    private Integer noonDose;

    @Column(name = "afternoon_dose")
    private Integer afternoonDose;

    @Column(name = "evening_dose")
    private Integer eveningDose;

    @Column(name = "duration_days")
    private Integer durationDays;

    @Column(name = "quantity")
    private Integer quantity; // Tổng số lượng (tự tính = tổng liều các buổi x số ngày)

    @Column(name = "before_after_meal", length = 50)
    private String beforeAfterMeal; // "Trước ăn" / "Sau ăn"

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;
}
