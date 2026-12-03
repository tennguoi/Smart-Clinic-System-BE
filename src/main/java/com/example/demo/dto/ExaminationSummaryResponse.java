// src/main/java/com/example/demo/dto/ExaminationSummaryResponse.java
package com.example.demo.dto;
import com.example.demo.dto.prescription.PrescriptionResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record ExaminationSummaryResponse(
        UUID recordId,
        UUID patientId,
        String patientName,
        String diagnosis,
        String treatmentNotes,
        LocalDateTime createdAt,
        PrescriptionResponse prescription,
        List<ExaminationServiceItem> services,
        BigDecimal totalServiceAmount,
        String icd10Code,
        String icd10Name,
        String status,
        VitalsInfo vitals,
        String chiefComplaint,
        String history,
        String physicalExam,
        String conclusion,
        LocalDate followUpDate
) {
    public record VitalsInfo(
            Double temperature,
            Integer bpSystolic,
            Integer bpDiastolic,
            Integer heartRate,
            Integer respiratoryRate,
            Double weight,
            Double height,
            Double bmi,
            Integer spo2
    ) {}

    public record ExaminationServiceItem(
            String serviceId,
            String serviceName,
            String category,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice,
            String note
    ) {}
}