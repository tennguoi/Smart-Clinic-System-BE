package com.example.demo.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MedicineResponse(
        UUID medicineId,
        String code,
        String name,
        String genericName,
        String unit,
        String dosageForm,
        BigDecimal price,
        Boolean isActive
) {
}
