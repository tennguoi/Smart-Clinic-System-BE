// src/main/java/com/example/demo/service/BillingService.java
package com.example.demo.service;

import com.example.demo.dto.ExaminationSummaryResponse;
import com.example.demo.dto.billing.*;
import com.example.demo.entity.*;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.repository.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class BillingService {

    private final BillingRecordRepository billingRepo;
    private final MedicalRecordRepository medicalRecordRepo;
    private final ServiceRepository serviceRepo;
    private final UserRepository userRepo;
    private final PdfExportService pdfExportService;

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private boolean hasRole(String role) {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + role.toUpperCase()));
    }

    // ==================== TẠO HÓA ĐƠN TỪ EXAMINATION SUMMARY ====================
    @Transactional
    public BillingResponseDTO createInvoiceFromExaminationSummary(
            ExaminationSummaryResponse summary,
            User doctor) {

        // Kiểm tra đã có hóa đơn chưa
        Optional<BillingRecord> existing = billingRepo.findByMedicalRecord_RecordId(summary.recordId());
        if (existing.isPresent()) {
            throw new RuntimeException("Hóa đơn đã được tạo cho buổi khám này");
        }

        // Kiểm tra có dịch vụ không
        if (summary.services() == null || summary.services().isEmpty()) {
            throw new RuntimeException("Chưa có dịch vụ nào để tạo hóa đơn");
        }

        MedicalRecord record = medicalRecordRepo.findById(summary.recordId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ khám"));

        // Tạo hóa đơn mới
        BillingRecord billing = BillingRecord.builder()
                .users(doctor)
                .medicalRecord(record)
                .paymentMethod(PaymentMethod.Cash)
                .paymentStatus(PaymentStatus.Pending)
                .totalAmount(summary.totalServiceAmount())
                .finalAmount(summary.totalServiceAmount())
                .amountPaid(BigDecimal.ZERO)
                .build();

        // Thêm từng dịch vụ vào hóa đơn
        for (ExaminationSummaryResponse.ExaminationServiceItem item : summary.services()) {
            com.example.demo.entity.Service svc = serviceRepo.findById(item.serviceId())
                    .orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại: " + item.serviceId()));

            BillingDetail detail = BillingDetail.builder()
                    .billingRecord(billing)
                    .service(svc)
                    .quantity(item.quantity())
                    .unitPrice(item.unitPrice())
                    .subTotal(item.totalPrice())
                    .description(item.note())
                    .build();

            billing.getDetails().add(detail);
        }

        billingRepo.save(billing);
        return toDto(billing);
    }

    // ==================== TASK 3.7: TỰ SINH CHARGE KHI CHỈ ĐỊNH ====================
    /**
     * Tự động ghi nhận chi phí vào hóa đơn nháp (DRAFT) của bệnh nhân khi bác sĩ
     * chỉ định dịch vụ CLS / thêm dịch vụ khám. Nếu bệnh nhân chưa có hóa đơn nháp
     * → tự tạo mới. Hóa đơn đã PAID → tạo hóa đơn nháp mới cho các charge tiếp theo.
     *
     * Bác sĩ KHÔNG tự tạo hóa đơn thủ công — mọi chi phí phát sinh tự động tại đây.
     */
    @Transactional
    public BillingResponseDTO addServiceCharge(MedicalRecord record, com.example.demo.entity.Service service,
                                               Integer quantity, String note, User actor) {
        int qty = (quantity != null && quantity > 0) ? quantity : 1;
        BigDecimal subTotal = service.getPrice().multiply(BigDecimal.valueOf(qty));

        BillingRecord billing = billingRepo
                .findByMedicalRecord_RecordIdAndPaymentStatus(record.getRecordId(), PaymentStatus.Pending)
                .orElseGet(() -> billingRepo.save(BillingRecord.builder()
                        .users(actor != null ? actor : record.getDoctor())
                        .medicalRecord(record)
                        .paymentMethod(PaymentMethod.Cash)
                        .paymentStatus(PaymentStatus.Pending)
                        .invoiceStage(BillingRecord.InvoiceStage.DRAFT)
                        .totalAmount(BigDecimal.ZERO)
                        .finalAmount(BigDecimal.ZERO)
                        .amountPaid(BigDecimal.ZERO)
                        .insuranceApplied(false)
                        .insuranceCoverage(BigDecimal.ZERO)
                        .build()));

        BillingDetail detail = BillingDetail.builder()
                .billingRecord(billing)
                .service(service)
                .quantity(qty)
                .unitPrice(service.getPrice())
                .subTotal(subTotal)
                .description(note)
                .build();
        billing.getDetails().add(detail);

        billing.setTotalAmount(billing.getTotalAmount().add(subTotal));
        billing.setFinalAmount(billing.getFinalAmount().add(subTotal));
        // Nếu đã từng áp dụng BHYT → cập nhật lại phần đồng chi trả
        recalcInsurance(billing);

        billingRepo.save(billing);
        return toDto(billing);
    }

    /** Tính lại phần bệnh nhân đồng chi trả theo tỷ lệ BHYT đang lưu trên hóa đơn */
    private void recalcInsurance(BillingRecord billing) {
        if (Boolean.TRUE.equals(billing.getInsuranceApplied())
                && billing.getInsuranceCoverage() != null
                && billing.getInsuranceCoverage().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal coverage = billing.getInsuranceCoverage().min(BigDecimal.valueOf(100));
            BigDecimal insurancePart = billing.getFinalAmount()
                    .multiply(coverage).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            billing.setPatientCopayAmount(billing.getFinalAmount().subtract(insurancePart).max(BigDecimal.ZERO));
        } else {
            billing.setPatientCopayAmount(null);
        }
    }

    // ==================== TASK 3.7: CHỐT HÓA ĐƠN (LỄ TÂN/THU NGÂN) ====================
    /**
     * Lễ tân chốt số tiền của hóa đơn nháp: DRAFT → CONFIRMED.
     * Sau khi chốt, chỉ được thanh toán, không thêm charge mới tự động.
     */
    @Transactional
    public BillingResponseDTO confirm(UUID billId) {
        BillingRecord billing = billingRepo.findById(billId)
                .orElseThrow(() -> new RuntimeException("Hóa đơn không tồn tại"));

        if (billing.getPaymentStatus() == PaymentStatus.Paid) {
            throw new RuntimeException("Hóa đơn đã thanh toán, không cần chốt");
        }
        billing.setInvoiceStage(BillingRecord.InvoiceStage.CONFIRMED);
        return toDto(billingRepo.save(billing));
    }

    // ==================== TẠO HÓA ĐƠN ====================
    public BillingResponseDTO create(BillingCreateDTO dto) {
        // Task 3.7: Bác sĩ KHÔNG có quyền tạo hóa đơn — chỉ lễ tân / admin
        if (!hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Chỉ lễ tân và quản trị viên được tạo hóa đơn");

        User currentUser = getCurrentUser();
        MedicalRecord record = medicalRecordRepo.findById(dto.recordId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ khám"));

        BillingRecord billing = BillingRecord.builder()
                .users(currentUser)
                .medicalRecord(record)
                .paymentMethod(dto.paymentMethod())
                .paymentStatus(PaymentStatus.Pending)
                .totalAmount(BigDecimal.ZERO)
                .finalAmount(BigDecimal.ZERO)
                .amountPaid(BigDecimal.ZERO)
                .build();

        BigDecimal total = BigDecimal.ZERO;
        for (BillingItemDTO item : dto.items()) {
            // ✅ serviceId là String, không cần parse UUID
            com.example.demo.entity.Service svc = serviceRepo.findById(item.serviceId())
                    .orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại: " + item.serviceId()));

            BigDecimal subTotal = svc.getPrice().multiply(BigDecimal.valueOf(item.quantity()));

            BillingDetail detail = BillingDetail.builder()
                    .billingRecord(billing)
                    .service(svc)
                    .description(item.description())
                    .quantity(item.quantity())
                    .unitPrice(svc.getPrice())
                    .subTotal(subTotal)
                    .build();

            billing.getDetails().add(detail);
            total = total.add(subTotal);
        }

        billing.setTotalAmount(total);
        billing.setFinalAmount(total);
        billingRepo.save(billing);

        return toDto(billing);
    }

    // ==================== THANH TOÁN (có hỗ trợ BHYT — Task 3.7) ====================
    /**
     * Thu tiền viện phí — CHỈ lễ tân và ADMIN (nghiêm cấm BAC_SI).
     *
     * @param insuranceApplied bật khi bệnh nhân dùng BHYT
     * @param insuranceCoverage tỷ lệ BHYT chi trả (%) — vd 80
     *
     * patientCopayAmount = finalAmount − (finalAmount × coverage%)
     * Số tiền cần thu = patientCopayAmount khi có BHYT, ngược lại = finalAmount.
     */
    @Transactional
    public BillingResponseDTO pay(UUID billId, BigDecimal paidAmount, PaymentMethod method,
                                  Boolean insuranceApplied, String insuranceNumber, BigDecimal insuranceCoverage) {
        if (!hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Chỉ lễ tân và quản trị viên được thu tiền");

        BillingRecord billing = billingRepo.findById(billId)
                .orElseThrow(() -> new RuntimeException("Hóa đơn không tồn tại"));

        if (billing.getPaymentStatus() == PaymentStatus.Paid)
            throw new RuntimeException("Hóa đơn đã thanh toán");

        // Áp dụng BHYT nếu có yêu cầu
        if (insuranceApplied != null) {
            billing.setInsuranceApplied(insuranceApplied);
            billing.setInsuranceNumber(insuranceNumber);
            billing.setInsuranceCoverage(insuranceApplied
                    ? (insuranceCoverage != null ? insuranceCoverage : BigDecimal.ZERO)
                    : BigDecimal.ZERO);
        }
        recalcInsurance(billing);

        // Số tiền bệnh nhân cần trả (phần BHYT bảo lãnh không thu)
        BigDecimal amountDue = Boolean.TRUE.equals(billing.getInsuranceApplied())
                && billing.getPatientCopayAmount() != null
                && billing.getInsuranceCoverage() != null
                && billing.getInsuranceCoverage().compareTo(BigDecimal.ZERO) > 0
                        ? billing.getPatientCopayAmount()
                        : billing.getFinalAmount();

        BigDecimal newPaid = billing.getAmountPaid().add(paidAmount);
        if (newPaid.compareTo(amountDue) > 0)
            throw new RuntimeException("Số tiền thanh toán vượt quá công nợ bệnh nhân phải trả");

        billing.setAmountPaid(newPaid);
        billing.setPaymentMethod(method);

        if (newPaid.compareTo(amountDue) >= 0) {
            billing.setAmountPaid(amountDue);
            billing.setPaymentStatus(PaymentStatus.Paid);
            billing.setInvoiceStage(BillingRecord.InvoiceStage.PAID);
            billing.setPaidAt(LocalDateTime.now());
        } else if (billing.getInvoiceStage() == BillingRecord.InvoiceStage.DRAFT) {
            // Thanh toán một phần → hóa đơn đã được chốt
            billing.setInvoiceStage(BillingRecord.InvoiceStage.CONFIRMED);
        }

        billingRepo.save(billing);
        return toDto(billing);
    }

    // ==================== LẤY HÓA ĐƠN CHỜ THANH TOÁN ====================
    public Page<BillingResponseDTO> getPendingBills(Pageable pageable, String search) {
        if (!hasRole("BAC_SI") && !hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Không có quyền");

        Page<BillingRecord> page;

        if (search == null || search.isBlank()) {
            page = billingRepo.findByPaymentStatus(PaymentStatus.Pending, pageable);
        } else {
            page = billingRepo.searchPending(search, pageable);
        }

        return page.map(this::toDto);
    }

    // ==================== LẤY TẤT CẢ HÓA ĐƠN ====================
    public Page<BillingResponseDTO> getAll(Pageable pageable, String search) {
        if (!hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Không có quyền");

        Page<BillingRecord> page = (search == null || search.isBlank())
                ? billingRepo.findAll(pageable)
                : billingRepo.search(search, pageable);

        return page.map(this::toDto);
    }

    // ==================== LẤY CHI TIẾT HÓA ĐƠN ====================
    public BillingResponseDTO getById(UUID id) {
        if (!hasRole("BAC_SI") && !hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Không có quyền");

        return toDto(billingRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Hóa đơn không tồn tại")));
    }

    // ==================== CẬP NHẬT HÓA ĐƠN ====================
    @Transactional
    public BillingResponseDTO updateInvoice(UUID billId, BillingUpdateDTO dto) {
        BillingRecord billing = billingRepo.findById(billId)
                .orElseThrow(() -> new RuntimeException("Hóa đơn không tồn tại"));

        // Chỉ cho phép sửa khi chưa thanh toán gì
        if (billing.getAmountPaid().compareTo(BigDecimal.ZERO) > 0) {
            throw new RuntimeException("Không thể chỉnh sửa hóa đơn đã thu tiền");
        }
        if (billing.getPaymentStatus() != PaymentStatus.Pending) {
            throw new RuntimeException("Chỉ có thể chỉnh sửa hóa đơn đang chờ thanh toán");
        }

        // Xóa hết chi tiết cũ
        billing.getDetails().clear();

        BigDecimal newTotal = BigDecimal.ZERO;

        // Thêm chi tiết mới từ DTO
        for (BillingItemDTO itemDto : dto.items()) {
            // ✅ serviceId là String, không cần parse UUID
            com.example.demo.entity.Service service = serviceRepo.findById(itemDto.serviceId())
                    .orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại: " + itemDto.serviceId()));

            BigDecimal subTotal = service.getPrice().multiply(BigDecimal.valueOf(itemDto.quantity()));

            BillingDetail detail = BillingDetail.builder()
                    .billingRecord(billing)
                    .service(service)
                    .quantity(itemDto.quantity())
                    .unitPrice(service.getPrice())
                    .subTotal(subTotal)
                    .description(itemDto.description())
                    .build();

            billing.getDetails().add(detail);
            newTotal = newTotal.add(subTotal);
        }

        // Cập nhật tổng tiền
        billing.setTotalAmount(newTotal);
        billing.setFinalAmount(newTotal);

        billingRepo.save(billing);
        return toDto(billing);
    }

    // ==================== HELPER: CONVERT TO DTO ====================
    private BillingResponseDTO toDto(BillingRecord b) {
        var items = b.getDetails().stream()
                .map(d -> new BillingItemResponseDTO(
                        d.getService().getServiceId().toString(),
                        d.getService().getName(),
                        d.getQuantity(),
                        d.getUnitPrice(),
                        d.getSubTotal(),
                        d.getDescription()))
                .toList();

        BigDecimal remaining;
        if (Boolean.TRUE.equals(b.getInsuranceApplied()) && b.getPatientCopayAmount() != null) {
            remaining = b.getPatientCopayAmount().subtract(b.getAmountPaid()).max(BigDecimal.ZERO);
        } else {
            remaining = b.getFinalAmount().subtract(b.getAmountPaid()).max(BigDecimal.ZERO);
        }

        return new BillingResponseDTO(
                b.getBillId(),
                b.getMedicalRecord().getPatient().getFullName(),
                b.getMedicalRecord().getPatient().getPhone(),
                b.getCreatedAt(),
                b.getUsers().getFullName(),
                b.getTotalAmount(),
                b.getFinalAmount(),
                b.getAmountPaid(),
                remaining,
                b.getPaymentMethod(),
                b.getPaymentStatus(),
                b.getPaidAt(),
                items,
                b.getInvoiceStage() != null ? b.getInvoiceStage().name() : null,
                b.getInsuranceApplied(),
                b.getInsuranceNumber(),
                b.getInsuranceCoverage(),
                b.getPatientCopayAmount()
        );
    }

    // Bác sĩ chỉ xem hóa đơn của mình, lễ tân & admin xem tất cả
    public Page<BillingResponseDTO> getMyBills(Pageable pageable, String search) {
        User currentUser = getCurrentUser();

        // Nếu là bác sĩ (không phải lễ tân hoặc admin) → chỉ lấy hóa đơn của mình
        if (hasRole("BAC_SI") && !hasRole("TIEP_TAN") && !hasRole("ADMIN")) {
            Page<BillingRecord> page;
            if (search == null || search.isBlank()) {
                page = billingRepo.findByUsers_UserId(currentUser.getUserId(), pageable);
            } else {
                page = billingRepo.searchByDoctorId(currentUser.getUserId(), search, pageable);
            }
            return page.map(this::toDto);
        }
        return getAll(pageable, search);
    }
    public byte[] getInvoicePdf(UUID billId) {
        // Chỉ cho phép bác sĩ, lễ tân, admin
        if (!hasRole("BAC_SI") && !hasRole("TIEP_TAN") && !hasRole("ADMIN"))
            throw new AccessDeniedException("Không có quyền xuất hóa đơn");

        BillingRecord billing = billingRepo.findById(billId)
                .orElseThrow(() -> new RuntimeException("Hóa đơn không tồn tại"));

        return pdfExportService.generateInvoicePdf(billing);
    }
}