package com.example.demo.dto.prescription;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrescriptionItemResponse {
    private UUID itemId;
    private UUID medicineId;
    private String medicineName;
    private String unit;
    private String dosage;
    private String frequency;
    private String route;
    private Integer morningDose;
    private Integer noonDose;
    private Integer afternoonDose;
    private Integer eveningDose;
    private Integer durationDays;
    private Integer quantity;
    private String beforeAfterMeal;
    private String notes;
}
