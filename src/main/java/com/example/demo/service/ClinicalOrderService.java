package com.example.demo.service;

import com.example.demo.dto.AttachmentResponse;
import com.example.demo.dto.ClinicalOrderRequest;
import com.example.demo.dto.ClinicalOrderResponse;
import com.example.demo.entity.Attachment;
import com.example.demo.entity.ClinicalOrder;
import com.example.demo.entity.MedicalRecord;
import com.example.demo.entity.User;
import com.example.demo.exception.RecordLockedException;
import com.example.demo.repository.AttachmentRepository;
import com.example.demo.repository.ClinicalOrderRepository;
import com.example.demo.repository.MedicalRecordRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Chỉ định & Kết quả Cận lâm sàng (Task 3.3) + tự sinh charge (Task 3.7).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClinicalOrderService {

    private final ClinicalOrderRepository clinicalOrderRepository;
    private final AttachmentRepository attachmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final BillingService billingService;

    // ==================== TẠO CHỈ ĐỊNH ====================

    @Transactional
    public ClinicalOrderResponse create(ClinicalOrderRequest request, User doctor) {
        MedicalRecord record = resolveRecord(request);

        // Task 2.6 — Hồ sơ đã ký/khóa thì không được thêm chỉ định mới
        if (record.getStatus() != MedicalRecord.RecordStatus.DRAFT) {
            throw new RecordLockedException("Hồ sơ đã ký và bị khóa, không thể thêm chỉ định cận lâm sàng");
        }

        com.example.demo.entity.Service service = serviceRepository.findById(request.serviceId())
                .orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại: " + request.serviceId()));

        ClinicalOrder.OrderType orderType = parseOrderType(request.orderType());

        ClinicalOrder order = ClinicalOrder.builder()
                .medicalRecord(record)
                .queueId(request.queueId() != null ? request.queueId() : record.getQueueId())
                .orderType(orderType)
                .service(service)
                .status(ClinicalOrder.OrderStatus.ORDERED)
                .quantity(request.quantity() != null && request.quantity() > 0 ? request.quantity() : 1)
                .note(request.note())
                .resultText(request.resultText())
                .orderedBy(doctor)
                .build();

        order = clinicalOrderRepository.save(order);

        // Task 3.7 — TỰ ĐỘNG sinh charge vào hóa đơn nháp của bệnh nhân
        try {
            billingService.addServiceCharge(record, service, order.getQuantity(),
                    "[CLS] " + service.getName() + (request.note() != null ? " — " + request.note() : ""),
                    doctor);
        } catch (Exception e) {
            log.warn("⚠️ Không tự sinh được charge cho chỉ định CLS {}: {}", order.getOrderId(), e.getMessage());
        }

        return toResponse(order);
    }

    // ==================== TRA CỨU ====================

    @Transactional(readOnly = true)
    public List<ClinicalOrderResponse> list(UUID recordId, UUID queueId, String status) {
        ClinicalOrder.OrderStatus statusEnum = null;
        if (status != null && !status.isBlank()) {
            try {
                statusEnum = ClinicalOrder.OrderStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // Status không hợp lệ → bỏ qua filter
            }
        }
        return clinicalOrderRepository
                .findOrders(recordId, queueId, statusEnum).stream()
                .map(this::toResponse)
                .toList();
    }

    // ==================== CẬP NHẬT TRẠNG THÁI / KẾT QUẢ ====================

    @Transactional
    public ClinicalOrderResponse updateStatus(UUID orderId, String status, User actor) {
        ClinicalOrder order = getOrder(orderId);
        ClinicalOrder.OrderStatus newStatus;
        try {
            newStatus = ClinicalOrder.OrderStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ: " + status);
        }

        // Chỉ cho phép chuyển tiếp: ORDERED → IN_PROGRESS → DONE
        if (order.getStatus() == ClinicalOrder.OrderStatus.DONE) {
            throw new IllegalStateException("Chỉ định đã có kết quả, không thể đổi trạng thái");
        }

        order.setStatus(newStatus);
        if (newStatus == ClinicalOrder.OrderStatus.DONE) {
            order.setPerformedBy(actor);
            order.setPerformedAt(java.time.LocalDateTime.now());
        }
        return toResponse(clinicalOrderRepository.save(order));
    }

    @Transactional
    public ClinicalOrderResponse saveResult(UUID orderId, String resultText, User actor) {
        ClinicalOrder order = getOrder(orderId);
        order.setResultText(resultText);
        order.setStatus(ClinicalOrder.OrderStatus.DONE);
        order.setPerformedBy(actor);
        order.setPerformedAt(java.time.LocalDateTime.now());
        return toResponse(clinicalOrderRepository.save(order));
    }

    // ==================== ĐÍNH KÈM FILE KẾT QUẢ ====================

    /**
     * Upload file kết quả CLS (PDF/JPG/PNG ≤ 15MB) — validate MIME + dung lượng.
     */
    @Transactional
    public AttachmentResponse uploadAttachment(UUID orderId, MultipartFile file, User actor) {
        ClinicalOrder order = getOrder(orderId);

        String fileUrl = fileStorageService.saveClinicalFile(file); // tự validate 15MB + MIME

        Attachment attachment = Attachment.builder()
                .clinicalOrder(order)
                .fileUrl(fileUrl)
                .fileName(file.getOriginalFilename())
                .fileType(file.getContentType())
                .fileSize(file.getSize())
                .uploadedBy(actor)
                .build();

        return toAttachmentResponse(attachmentRepository.save(attachment));
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> listAttachments(UUID orderId) {
        getOrder(orderId); // đảm bảo order tồn tại
        return attachmentRepository.findByClinicalOrder_OrderIdOrderByUploadedAtDesc(orderId).stream()
                .map(this::toAttachmentResponse)
                .toList();
    }

    // ==================== HELPERS ====================

    private ClinicalOrder getOrder(UUID orderId) {
        return clinicalOrderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy chỉ định: " + orderId));
    }

    /** Ưu tiên recordId; nếu chỉ có queueId → lấy/sinh hồ sơ của lượt khám hiện tại */
    private MedicalRecord resolveRecord(ClinicalOrderRequest request) {
        if (request.recordId() != null) {
            return medicalRecordRepository.findById(request.recordId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án: " + request.recordId()));
        }
        if (request.queueId() != null) {
            return medicalRecordRepository.findByQueueId(request.queueId())
                    .orElseThrow(() -> new RuntimeException(
                            "Chưa có hồ sơ bệnh án cho lượt khám này: " + request.queueId()));
        }
        throw new IllegalArgumentException("Cần cung cấp recordId hoặc queueId");
    }

    private ClinicalOrder.OrderType parseOrderType(String orderType) {
        if (orderType == null || orderType.isBlank()) {
            return ClinicalOrder.OrderType.LAB;
        }
        try {
            return ClinicalOrder.OrderType.valueOf(orderType.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ClinicalOrder.OrderType.LAB;
        }
    }

    private ClinicalOrderResponse toResponse(ClinicalOrder order) {
        var service = order.getService();
        return new ClinicalOrderResponse(
                order.getOrderId(),
                order.getMedicalRecord() != null ? order.getMedicalRecord().getRecordId() : null,
                order.getQueueId(),
                order.getOrderType() != null ? order.getOrderType().name() : null,
                order.getOrderType() != null ? order.getOrderType().getLabel() : null,
                service.getServiceId(),
                service.getName(),
                service.getCategory() != null ? service.getCategory().getDisplayName() : null,
                service.getPrice(),
                order.getQuantity(),
                service.getPrice().multiply(java.math.BigDecimal.valueOf(order.getQuantity())),
                order.getStatus() != null ? order.getStatus().name() : null,
                order.getStatus() != null ? order.getStatus().getLabel() : null,
                order.getResultText(),
                order.getNote(),
                order.getOrderedBy() != null ? order.getOrderedBy().getUserId() : null,
                order.getOrderedBy() != null ? order.getOrderedBy().getFullName() : null,
                order.getPerformedBy() != null ? order.getPerformedBy().getFullName() : null,
                order.getPerformedAt(),
                order.getCreatedAt(),
                attachmentRepository.findByClinicalOrder_OrderIdOrderByUploadedAtDesc(order.getOrderId()).stream()
                        .map(this::toAttachmentResponse)
                        .toList());
    }

    private AttachmentResponse toAttachmentResponse(Attachment attachment) {
        return new AttachmentResponse(
                attachment.getAttachmentId(),
                attachment.getClinicalOrder() != null ? attachment.getClinicalOrder().getOrderId() : null,
                attachment.getFileUrl(),
                attachment.getFileName(),
                attachment.getFileType(),
                attachment.getFileSize(),
                attachment.getUploadedBy() != null ? attachment.getUploadedBy().getFullName() : null,
                attachment.getUploadedAt());
    }

    /** Lấy user hiện tại từ SecurityContext (dùng khi controller không truyền) */
    public User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElse(null);
    }
}
