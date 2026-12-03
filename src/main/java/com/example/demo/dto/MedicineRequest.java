package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MedicineRequest(
        @Size(max = 50, message = "Mã thuốc tối đa 50 ký tự")
        String code,

        @NotBlank(message = "Tên thuốc không được để trống")
        @Size(max = 255, message = "Tên thuốc tối đa 255 ký tự")
        String name,

        String genericName,
        String unit,
        String dosageForm,
        BigDecimal price,
        Boolean isActive
) {
}
