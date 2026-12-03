package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class MedicalRecordRequest {
    private UUID patientId; // optional
    private String patientName;

    @NotBlank(message = "Chẩn đoán bệnh không được để trống")
    private String diagnosis;

    private String treatmentNotes;

    // ==== Bổ sung (Task 2.5) ====
    private String chiefComplaint;
    private String history;
    private String physicalExam;
    private String icd10Code;
    private String icd10Name;
    private String conclusion;
    private LocalDate followUpDate;

    // Sinh hiệu
    private Double temperature;
    private Integer bpSystolic;
    private Integer bpDiastolic;
    private Integer heartRate;
    private Integer respiratoryRate;
    private Double weight;
    private Double height;
    private Integer spo2;
}
