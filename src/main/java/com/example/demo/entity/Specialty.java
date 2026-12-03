package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Chuyên khoa khám bệnh (Nội khoa, Ngoại khoa, Nhi khoa, Răng Hàm Mặt ...).
 * Liên kết nhiều-nhiều với bác sĩ qua bảng trung gian doctor_specialties.
 */
@Entity
@Table(name = "specialties", uniqueConstraints = {
        @UniqueConstraint(name = "uq_specialty_name", columnNames = "name"),
        @UniqueConstraint(name = "uq_specialty_code", columnNames = "code")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Specialty {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "specialty_id", nullable = false, updatable = false)
    private UUID specialtyId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (isActive == null) {
            isActive = true;
        }
    }
}
