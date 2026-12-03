package com.example.demo.dto.prescription;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class StructuredPrescriptionRequest {

    @NotNull(message = "recordId không được để trống")
    private UUID recordId;

    private String instructions;

    @NotEmpty(message = "Đơn thuốc phải có ít nhất một loại thuốc")
    @Valid
    private List<PrescriptionItemRequest> items;
}
