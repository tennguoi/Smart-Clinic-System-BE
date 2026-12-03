package com.example.demo.dto.prescription;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrescriptionResponse {
    private UUID prescriptionId;
    private UUID recordId;
    private String drugs;
    private String instructions;
    private LocalDateTime issuedAt;
    @Builder.Default
    private List<PrescriptionItemResponse> items = new ArrayList<>();
}
