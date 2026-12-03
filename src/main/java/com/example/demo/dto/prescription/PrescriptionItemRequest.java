package com.example.demo.dto.prescription;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.UUID;

@Data
public class PrescriptionItemRequest {
    private UUID medicineId; // nullable cho phép gõ tay

    @NotBlank(message = "Tên thuốc không được để trống")
    private String medicineName;

    private String unit;
    private String dosage;
    private String frequency;
    private String route;
    private Integer morningDose;
    private Integer noonDose;
    private Integer afternoonDose;
    private Integer eveningDose;

    @Min(value = 1, message = "Số ngày dùng tối thiểu là 1")
    private Integer durationDays;

    @Min(value = 1, message = "Số lượng tối thiểu là 1")
    private Integer quantity;

    private String beforeAfterMeal;
    private String notes;
}
