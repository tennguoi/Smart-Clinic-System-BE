package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Danh mục thuốc dùng cho kê đơn có cấu trúc (Task 2.7).
 */
@Entity
@Table(name = "medicines", uniqueConstraints = {
        @UniqueConstraint(name = "uq_medicine_code", columnNames = "code")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Medicine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "medicine_id", nullable = false, updatable = false)
    private UUID medicineId;

    @Column(name = "code", length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 255)
    private String name; // Tên biệt dược (kèm hàm lượng), vd "Paracetamol 500mg"

    @Column(name = "generic_name", length = 255)
    private String genericName; // Hoạt chất

    @Column(name = "unit", length = 50)
    private String unit; // Viên, Ống, Gói...

    @Column(name = "dosage_form", length = 100)
    private String dosageForm; // Viên nén, Siro...

    @Column(name = "price", precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
