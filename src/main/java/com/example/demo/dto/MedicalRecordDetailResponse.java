package com.example.demo.dto;

import com.example.demo.dto.prescription.PrescriptionResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MedicalRecordDetailResponse {
    private UUID recordId;
    private UUID patientId;
    private String patientName;
    private UUID doctorId;
    private String doctorName;
    private String diagnosis;
    private String treatmentNotes;
    private LocalDateTime createdAt;
    private PrescriptionResponse prescription; // Đơn thuốc (có thể null nếu chưa có)
    private java.util.List<ExaminationSummaryResponse.ExaminationServiceItem> services;

    // ==== Bổ sung (Task 2.5 / 2.6) ====
    private String icd10Code;
    private String icd10Name;
    private String chiefComplaint;
    private String history;
    private String physicalExam;
    private String conclusion;
    private LocalDate followUpDate;
    private String status;
    private LocalDateTime signedAt;
    private String signedByName;
    private String signatureHash;
    private Double temperature;
    private Integer bpSystolic;
    private Integer bpDiastolic;
    private Integer heartRate;
    private Integer respiratoryRate;
    private Double weight;
    private Double height;
    private Double bmi;
    private Integer spo2;
}
