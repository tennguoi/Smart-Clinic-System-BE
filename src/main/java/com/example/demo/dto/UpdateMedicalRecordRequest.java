package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class UpdateMedicalRecordRequest {
    private UUID patientId; // optional
    private String patientName;

    @NotBlank(message = "Chẩn đoán bệnh không được để trống")
    private String diagnosis;

    private String treatmentNotes;

    // Thông tin đơn thuốc (có thể null nếu không muốn cập nhật)
    private PrescriptionUpdateRequest prescription;

    // ==== Bổ sung (Task 2.5) ====
    private String chiefComplaint;
    private String history;
    private String physicalExam;
    private String icd10Code;
    private String icd10Name;
    private String conclusion;
    private LocalDate followUpDate;

    private Double temperature;
    private Integer bpSystolic;
    private Integer bpDiastolic;
    private Integer heartRate;
    private Integer respiratoryRate;
    private Double weight;
    private Double height;
    private Integer spo2;

    @Data
    public static class PrescriptionUpdateRequest {
        private String drugs;
        private String instructions;
    }
}
