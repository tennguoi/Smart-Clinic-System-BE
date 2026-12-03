package com.example.demo.controller;

import com.example.demo.dto.*;
import com.example.demo.dto.PatientHistorySearchResponse;
import com.example.demo.dto.prescription.AddPrescriptionRequest;
import com.example.demo.entity.MedicalRecord;
import com.example.demo.repository.MedicalRecordRepository;
import com.example.demo.service.MedicalRecordService;
import com.example.demo.service.PdfExportService;
import com.example.demo.util.JwtUtil;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/doctor/medical-records")
@PreAuthorize("hasAnyRole('ADMIN', 'BAC_SI')")
public class DoctorMedicalRecordController {

    private final MedicalRecordService medicalRecordService;
    private final PdfExportService pdfExportService;
    private final MedicalRecordRepository medicalRecordRepository;
    private final JwtUtil jwtUtil;
    private final com.example.demo.repository.UserRepository userRepository;

    public DoctorMedicalRecordController(MedicalRecordService medicalRecordService,
            PdfExportService pdfExportService,
            MedicalRecordRepository medicalRecordRepository,
            JwtUtil jwtUtil,
            com.example.demo.repository.UserRepository userRepository) {
        this.medicalRecordService = medicalRecordService;
        this.pdfExportService = pdfExportService;
        this.medicalRecordRepository = medicalRecordRepository;
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    @GetMapping("/search")
    public ResponseEntity<List<MedicalRecordResponse>> searchMine(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        // 1. Lấy token sạch (bỏ chữ Bearer)
        String token = extractToken(authorization);

        // 2. Lấy ID bác sĩ từ token
        UUID userId = jwtUtil.getUserIdFromToken(token);

        // 3. Lấy roles từ token
        List<String> roles = jwtUtil.getRolesFromToken(token);

        // 3. Đóng gói dữ liệu vào SearchCriteria
        MedicalRecordSearchCriteria criteria = new MedicalRecordSearchCriteria();
        criteria.setKeyword(keyword);
        criteria.setStartDate(startDate);
        criteria.setEndDate(endDate);

        // Nếu là Admin, không filter theo doctorId (xem tất cả)
        // Nếu là Bác sĩ, chỉ xem hồ sơ của mình
        if (!roles.contains("ROLE_ADMIN")) {
            criteria.setDoctorId(userId);
        }

        // 4. Gọi Service
        return ResponseEntity.ok(medicalRecordService.searchMyRecords(criteria));
    }

    @GetMapping("/history-summary")
    public ResponseEntity<List<PatientHistorySummaryResponse>> getHistorySummary(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        String token = extractToken(authorization);
        UUID userId = jwtUtil.getUserIdFromToken(token);
        List<String> roles = jwtUtil.getRolesFromToken(token);

        MedicalRecordSearchCriteria criteria = new MedicalRecordSearchCriteria();
        criteria.setKeyword(keyword);
        criteria.setStartDate(startDate);
        criteria.setEndDate(endDate);

        if (!roles.contains("ROLE_ADMIN")) {
            criteria.setDoctorId(userId);
        }

        return ResponseEntity.ok(medicalRecordService.getPatientHistorySummary(criteria));
    }

    @PostMapping
    public ResponseEntity<MedicalRecordResponse> create(
            @RequestHeader("Authorization") String authorization,
            @Valid @RequestBody MedicalRecordRequest request) {
        return ResponseEntity.ok(medicalRecordService.create(authorization, request));
    }

    @PostMapping("/prescription")
    public ResponseEntity<?> addPrescription(@Valid @RequestBody AddPrescriptionRequest request) {
        medicalRecordService.addPrescriptionToRecord(request);
        return new ResponseEntity<>(HttpStatus.CREATED);
    }

    /**
     * Lưu đơn thuốc có cấu trúc (Task 2.7)
     */
    @PostMapping("/prescription-structured")
    public ResponseEntity<com.example.demo.dto.prescription.PrescriptionResponse> saveStructuredPrescription(
            @Valid @RequestBody com.example.demo.dto.prescription.StructuredPrescriptionRequest request) {
        return ResponseEntity.ok(medicalRecordService.saveStructuredPrescription(request));
    }

    @GetMapping("/patient/{patientId}")
    public ResponseEntity<List<MedicalRecordResponse>> listByPatient(@PathVariable UUID patientId) {
        return ResponseEntity.ok(medicalRecordService.listByPatient(patientId));
    }

    /**
     * Tra cứu lịch sử khám bệnh của bệnh nhân theo SĐT, CCCD hoặc số bảo hiểm y tế
     */
    @GetMapping("/patient-history")
    public ResponseEntity<PatientHistorySearchResponse> searchPatientHistory(
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String idNumber,
            @RequestParam(required = false) String insuranceNumber) {
        return ResponseEntity.ok(medicalRecordService.searchPatientHistory(phone, idNumber, insuranceNumber));
    }

    // GIỮ NGUYÊN TÊN CŨ
    @GetMapping("/mine")
    public ResponseEntity<List<MedicalRecordResponse>> listMine(
            @RequestHeader("Authorization") String authorization) {
        return ResponseEntity.ok(medicalRecordService.listMyCreated(authorization));
    }

    @GetMapping("/{recordId}")
    public ResponseEntity<MedicalRecordDetailResponse> getRecordDetail(@PathVariable UUID recordId) {
        try {
            return ResponseEntity.ok(medicalRecordService.getRecordDetail(recordId));
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping("/{recordId}")
    public ResponseEntity<MedicalRecordDetailResponse> updateRecord(
            @PathVariable UUID recordId,
            @Valid @RequestBody UpdateMedicalRecordRequest request) {
        // Không bọc try/catch để RecordLockedException -> 409 được GlobalExceptionHandler xử lý
        return ResponseEntity.ok(medicalRecordService.updateRecord(recordId, request));
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<Void> deleteRecord(@PathVariable UUID recordId) {
        medicalRecordService.deleteRecord(recordId);
        return ResponseEntity.ok().build();
    }

    /**
     * Ký số & hoàn tất hồ sơ bệnh án (Task 2.6)
     */
    @PostMapping("/{recordId}/sign")
    public ResponseEntity<MedicalRecordDetailResponse> signRecord(@PathVariable UUID recordId) {
        return ResponseEntity.ok(medicalRecordService.sign(recordId, currentUser()));
    }

    /**
     * Khóa vĩnh viễn hồ sơ (chỉ Admin)
     */
    @PostMapping("/{recordId}/lock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MedicalRecordDetailResponse> lockRecord(@PathVariable UUID recordId) {
        return ResponseEntity.ok(medicalRecordService.lock(recordId, currentUser()));
    }

    /**
     * Khôi phục hồ sơ đã lưu trữ (chỉ Admin)
     */
    @PostMapping("/{recordId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> restoreRecord(@PathVariable UUID recordId) {
        medicalRecordService.restore(recordId);
        return ResponseEntity.ok().build();
    }

    private com.example.demo.entity.User currentUser() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }

    // Export PDF phiếu khám bệnh
    @GetMapping("/{recordId}/export-pdf")
    public ResponseEntity<?> exportRecordAsPdf(@PathVariable UUID recordId) {
        try {
            MedicalRecord record = medicalRecordRepository.findById(recordId)
                    .orElseThrow(() -> new RuntimeException("Hồ sơ không tồn tại"));
            byte[] pdf = pdfExportService.generateMedicalRecordPdf(record);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header("Content-Disposition", "attachment; filename=\"HoSoBenhAn_" + recordId + ".pdf\"")
                    .body(pdf);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    private String extractToken(String bearerToken) {
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return bearerToken;
    }
}
