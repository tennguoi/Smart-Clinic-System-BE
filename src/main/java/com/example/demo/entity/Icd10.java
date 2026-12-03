package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Danh mục mã bệnh ICD-10 (ngoại trú).
 */
@Entity
@Table(name = "icd10_catalog")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Icd10 {

    @Id
    @Column(name = "code", length = 10, nullable = false)
    private String code; // ví dụ "J06.9", "I10"

    @Column(name = "name_vi", nullable = false, length = 500)
    private String nameVi; // Tên tiếng Việt

    @Column(name = "chapter", length = 255)
    private String chapter; // Chương bệnh

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;
}
