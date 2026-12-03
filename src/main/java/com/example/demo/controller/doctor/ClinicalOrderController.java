package com.example.demo.controller.doctor;

import com.example.demo.dto.AttachmentResponse;
import com.example.demo.dto.ClinicalOrderRequest;
import com.example.demo.dto.ClinicalOrderResponse;
import com.example.demo.service.ClinicalOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * API Chỉ định & Kết quả Cận lâm sàng (Task 3.3) — quyền BÁC SĨ / ADMIN
 * (được SecurityConfig quản tại /api/doctor/**).
 */
@RestController
@RequestMapping("/api/doctor/orders")
@PreAuthorize("hasAnyRole('BAC_SI', 'ADMIN')")
@RequiredArgsConstructor
public class ClinicalOrderController {

    private final ClinicalOrderService clinicalOrderService;

    /** Tạo chỉ định CLS — đồng thời tự sinh charge vào hóa đơn nháp (Task 3.7) */
    @PostMapping
    public ResponseEntity<ClinicalOrderResponse> create(@Valid @RequestBody ClinicalOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(clinicalOrderService.create(request, clinicalOrderService.currentUser()));
    }

    /** Danh sách chỉ định: lọc theo recordId / queueId / status */
    @GetMapping
    public ResponseEntity<List<ClinicalOrderResponse>> list(
            @RequestParam(required = false) UUID recordId,
            @RequestParam(required = false) UUID queueId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(clinicalOrderService.list(recordId, queueId, status));
    }

    /** Cập nhật trạng thái chỉ định: ORDERED → IN_PROGRESS → DONE */
    @PatchMapping("/{orderId}/status")
    public ResponseEntity<ClinicalOrderResponse> updateStatus(
            @PathVariable UUID orderId,
            @RequestParam String status) {
        return ResponseEntity.ok(clinicalOrderService.updateStatus(orderId, status, clinicalOrderService.currentUser()));
    }

    /** Nhập kết quả dạng text → chuyển DONE */
    @PutMapping("/{orderId}/result")
    public ResponseEntity<ClinicalOrderResponse> saveResult(
            @PathVariable UUID orderId,
            @RequestBody java.util.Map<String, String> body) {
        String resultText = body.getOrDefault("resultText", "");
        return ResponseEntity.ok(clinicalOrderService.saveResult(orderId, resultText, clinicalOrderService.currentUser()));
    }

    /** Upload file kết quả (PDF/JPG/PNG ≤ 15MB) */
    @PostMapping(value = "/{orderId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @PathVariable UUID orderId,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(clinicalOrderService.uploadAttachment(orderId, file, clinicalOrderService.currentUser()));
    }

    /** Danh sách file đính kèm của chỉ định */
    @GetMapping("/{orderId}/attachments")
    public ResponseEntity<List<AttachmentResponse>> listAttachments(@PathVariable UUID orderId) {
        return ResponseEntity.ok(clinicalOrderService.listAttachments(orderId));
    }
}
