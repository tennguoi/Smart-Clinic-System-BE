// src/main/java/com/example/demo/service/AppointmentService.java
package com.example.demo.service;

import com.example.demo.dto.appointment.AppointmentHistoryResponse;
import com.example.demo.dto.appointment.AppointmentRequest;
import com.example.demo.dto.appointment.AppointmentResponse;
import com.example.demo.dto.ServiceResponse;
import com.example.demo.entity.Appointment;
import com.example.demo.entity.AppointmentHistory;
import com.example.demo.entity.DoctorTimeSlot;
import com.example.demo.entity.Patient;
import com.example.demo.entity.User;
import com.example.demo.repository.AppointmentHistoryRepository;
import com.example.demo.repository.AppointmentRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.util.CodeGenerator;
import com.example.demo.repository.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;

@org.springframework.stereotype.Service
public class AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);

    private final AppointmentRepository repo;
    private final UserRepository userRepo;
    private final ServiceRepository serviceRepo;
    private final EmailService emailService;
    private final PatientRepository patientRepo;
    private final ScheduleService scheduleService;
    private final AppointmentHistoryRepository historyRepo;

    @org.springframework.beans.factory.annotation.Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Autowired
    public AppointmentService(AppointmentRepository repo, UserRepository userRepo, ServiceRepository serviceRepo,
            EmailService emailService, PatientRepository patientRepo,
            ScheduleService scheduleService, AppointmentHistoryRepository historyRepo) {
        this.repo = repo;
        this.userRepo = userRepo;
        this.serviceRepo = serviceRepo;
        this.emailService = emailService;
        this.patientRepo = patientRepo;
        this.scheduleService = scheduleService;
        this.historyRepo = historyRepo;
    }

    @Transactional
    public AppointmentResponse quickBook(AppointmentRequest req) {
        if (req.appointmentTime().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Thời gian hẹn phải từ thời điểm hiện tại trở về sau.");
        }

        DoctorTimeSlot slot = reserveSlotIfAny(req);

        Appointment entity = Appointment.builder()
                .patientName(req.patientName())
                .phone(req.phone())
                .email(req.email())
                .appointmentTime(req.appointmentTime())
                .notes(req.notes())
                .quickBook(true)
                .services(resolveServices(req.serviceIds()))
                .doctor(resolveDoctor(req.doctorId(), slot))
                .timeSlot(slot)
                .appointmentCode(generateUniqueCode())
                .build();

        final Appointment savedEntity = repo.save(entity);

        // Prepare service names for email
        List<String> serviceNames = prepareServiceNames(req.serviceIds());

        // Send email notification (async, won't block)
        sendEmailSafely(() -> {
            if (savedEntity.getEmail() != null && !savedEntity.getEmail().trim().isEmpty()) {
                String magicLink = frontendUrl + "/appointments/tracking?code="
                        + savedEntity.getAppointmentCode();
                emailService.sendNewAppointmentNotification(
                        savedEntity.getEmail(),
                        savedEntity.getPatientName(),
                        savedEntity.getAppointmentCode(),
                        savedEntity.getAppointmentTime(),
                        savedEntity.getNotes(),
                        serviceNames,
                        magicLink);
                log.info("✓ Email sent to: " + savedEntity.getEmail());
            }
        }, "quickBook", savedEntity.getEmail());

        return toResponse(savedEntity);
    }

    @Transactional
    public AppointmentResponse create(AppointmentRequest req) {
        if (req.appointmentTime().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Thời gian hẹn phải từ thời điểm hiện tại trở về sau.");
        }

        DoctorTimeSlot slot = reserveSlotIfAny(req);

        Appointment entity = Appointment.builder()
                .patientName(req.patientName())
                .phone(req.phone())
                .email(req.email())
                .appointmentTime(req.appointmentTime())
                .notes(req.notes())
                .quickBook(false)
                .services(resolveServices(req.serviceIds()))
                .doctor(resolveDoctor(req.doctorId(), slot))
                .timeSlot(slot)
                .appointmentCode(generateUniqueCode())
                .build();

        final Appointment savedEntity = repo.save(entity);

        // Prepare service names for email
        List<String> serviceNames = prepareServiceNames(req.serviceIds());

        // Send email notification (async, won't block)
        sendEmailSafely(() -> {
            if (savedEntity.getEmail() != null && !savedEntity.getEmail().trim().isEmpty()) {
                String magicLink = frontendUrl + "/appointments/tracking?code="
                        + savedEntity.getAppointmentCode();
                emailService.sendNewAppointmentNotification(
                        savedEntity.getEmail(),
                        savedEntity.getPatientName(),
                        savedEntity.getAppointmentCode(),
                        savedEntity.getAppointmentTime(),
                        savedEntity.getNotes(),
                        serviceNames,
                        magicLink);
                log.info("✓ Email sent to: " + savedEntity.getEmail());
            }
        }, "create", savedEntity.getEmail());

        return toResponse(savedEntity);
    }

    // Phương thức cũ (giữ nguyên)
    public List<AppointmentResponse> listByStatus(Appointment.Status status) {
        return repo.findByStatus(status).stream()
                .sorted((a1, a2) -> a2.getCreatedAt().compareTo(a1.getCreatedAt()))
                .map(this::toResponse)
                .toList();
    }

    public List<AppointmentResponse> listBy(Appointment.Status status, String phone, String patientName) {
        var results = repo.findByStatus(status);

        if (phone != null && !phone.isBlank()) {
            String searchPhone = phone.trim();
            results = results.stream()
                    .filter(a -> a.getPhone().contains(searchPhone))
                    .toList();
        }
        if (patientName != null && !patientName.isBlank()) {
            String searchName = patientName.trim().toLowerCase();
            results = results.stream()
                    .filter(a -> a.getPatientName().toLowerCase().contains(searchName))
                    .toList();
        }

        return results.stream()
                .sorted((a1, a2) -> a2.getCreatedAt().compareTo(a1.getCreatedAt()))
                .map(this::toResponse)
                .toList();
    }

    // =========================================================
    // 4. TÌM KIẾM + PHÂN TRANG CHO LỄ TÂN
    // =========================================================

    public Page<AppointmentResponse> searchAppointments(String status, String keyword, int page, int size) {
        Appointment.Status st;
        try {
            st = Appointment.Status.valueOf(status.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ: " + status);
        }

        // keyword rỗng => truyền null để repo bỏ filter LIKE
        String kw = (keyword == null || keyword.trim().isEmpty())
                ? null
                : keyword.trim();

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by("createdAt").descending());

        Page<Appointment> data = repo.search(st, kw, pageable);
        return data.map(this::toResponse);
    }

    // =========================================================
    // 5. CẬP NHẬT TRẠNG THÁI (VÒNG ĐỜI 6 TRẠNG THÁI + LÝ DO HỦY)
    // =========================================================

    @Transactional
    public AppointmentResponse updateStatus(UUID id, Appointment.Status status, String cancelReason) {
        Appointment appt = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Appointment not found"));
        if (status == null) {
            throw new IllegalArgumentException("Trạng thái mới không được để trống");
        }

        Appointment.Status oldStatus = appt.getStatus();
        validateTransition(oldStatus, status);

        if (status == Appointment.Status.Cancelled
                && (cancelReason == null || cancelReason.trim().isEmpty())) {
            throw new IllegalArgumentException("Vui lòng nhập lý do hủy lịch hẹn");
        }

        User currentUser = currentUser();

        appt.setStatus(status);
        switch (status) {
            case Confirmed -> {
                if (appt.getConfirmedBy() == null) {
                    appt.setConfirmedBy(currentUser);
                    appt.setConfirmedAt(LocalDateTime.now());
                }
            }
            case CheckedIn -> appt.setCheckInAt(LocalDateTime.now());
            case Completed -> appt.setCompletedAt(LocalDateTime.now());
            case Cancelled -> {
                appt.setCancelReason(cancelReason.trim());
                appt.setCancelledBy(currentUser);
                appt.setCancelledAt(LocalDateTime.now());
                releaseSlot(appt);
            }
            case NoShow -> releaseSlot(appt);
            default -> {
            }
        }

        appt = repo.save(appt);
        recordHistory(appt, oldStatus, status, "STATUS_CHANGE",
                oldStatus != null ? oldStatus.name() : null, status.name(),
                status == Appointment.Status.Cancelled ? cancelReason : null, currentUser);

        // Send email notification for status change (only email, no SMS)
        if (oldStatus != status && appt.getEmail() != null && !appt.getEmail().isEmpty()) {
            final Appointment finalAppt = appt;
            final String newStatusStr = status.toString();

            sendEmailSafely(() -> {
                String magicLink = frontendUrl + "/appointments/tracking?code=" + finalAppt.getAppointmentCode();

                if ("Cancelled".equalsIgnoreCase(newStatusStr)) {
                    emailService.sendAppointmentCancellationNotification(
                            finalAppt.getEmail(),
                            finalAppt.getPatientName(),
                            finalAppt.getAppointmentCode(),
                            magicLink);
                } else if ("Confirmed".equalsIgnoreCase(newStatusStr)) {
                    String confirmerName = finalAppt.getConfirmedBy() != null
                            ? finalAppt.getConfirmedBy().getFullName()
                            : "Hệ thống";
                    emailService.sendAppointmentConfirmation(
                            finalAppt.getEmail(),
                            finalAppt.getPatientName(),
                            finalAppt.getAppointmentCode(),
                            finalAppt.getAppointmentTime().toString(),
                            confirmerName);
                } else {
                    emailService.sendAppointmentStatusChangeNotification(
                            finalAppt.getEmail(),
                            finalAppt.getPatientName(),
                            finalAppt.getAppointmentCode(),
                            newStatusStr,
                            magicLink);
                }
                log.info("✓ Status change email sent to: " + finalAppt.getEmail());
            }, "updateStatus", appt.getEmail());
        }

        return toResponse(appt);
    }

    @Transactional(readOnly = true)
    public List<AppointmentHistoryResponse> getHistory(UUID appointmentId) {
        return historyRepo.findByAppointmentIdOrderByChangedAtAsc(appointmentId).stream()
                .map(h -> new AppointmentHistoryResponse(
                        h.getHistoryId(),
                        h.getOldStatus() != null ? h.getOldStatus().name() : null,
                        h.getNewStatus() != null ? h.getNewStatus().name() : null,
                        h.getAction(),
                        h.getOldValue(),
                        h.getNewValue(),
                        h.getChangedBy() != null ? h.getChangedBy().getFullName() : null,
                        h.getChangedAt(),
                        h.getNote()))
                .toList();
    }

    // =========================================================
    // 6. CẬP NHẬT THÔNG TIN LỊCH HẸN (+ LỊCH SỬ DỜI GIỜ)
    // =========================================================

    @Transactional
    public AppointmentResponse updateInfo(UUID id, AppointmentRequest req) {
        if (req.appointmentTime().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Thời gian hẹn mới không được ở quá khứ.");
        }

        Appointment appt = repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Appointment not found with id: " + id));

        LocalDateTime oldTime = appt.getAppointmentTime();
        DoctorTimeSlot oldSlot = appt.getTimeSlot();

        // Nếu đổi sang slot mới → giữ chỗ slot mới và giải phóng slot cũ
        if (req.timeSlotId() != null && (oldSlot == null || !req.timeSlotId().equals(oldSlot.getSlotId()))) {
            DoctorTimeSlot newSlot = scheduleService.bookSlot(req.timeSlotId());
            appt.setTimeSlot(newSlot);
            appt.setDoctor(newSlot.getDoctor());
            if (oldSlot != null) {
                scheduleService.releaseSlot(oldSlot.getSlotId());
            }
        } else if (req.doctorId() != null) {
            appt.setDoctor(resolveDoctor(req.doctorId(), null));
        }

        appt.setPatientName(req.patientName());
        appt.setPhone(req.phone());
        appt.setEmail(req.email());
        appt.setAppointmentTime(req.appointmentTime());
        appt.setNotes(req.notes());
        appt.setServices(resolveServices(req.serviceIds()));

        appt = repo.save(appt);

        if (oldTime != null && !oldTime.isEqual(appt.getAppointmentTime())) {
            recordHistory(appt, appt.getStatus(), appt.getStatus(), "RESCHEDULE",
                    oldTime.toString(), appt.getAppointmentTime().toString(), null, currentUser());
        }

        // Prepare service names for email
        List<String> serviceNames = prepareServiceNames(req.serviceIds());

        // Send email notification (only email, no SMS)
        if (appt.getEmail() != null && !appt.getEmail().isEmpty()) {
            final Appointment finalAppt = appt;
            final LocalDateTime finalOldTime = oldTime;

            sendEmailSafely(() -> {
                String magicLink = frontendUrl + "/appointments/tracking?code=" + finalAppt.getAppointmentCode();

                if (finalOldTime != null && !finalOldTime.isEqual(finalAppt.getAppointmentTime())) {
                    emailService.sendAppointmentUpdateNotification(
                            finalAppt.getEmail(),
                            finalAppt.getPatientName(),
                            finalAppt.getAppointmentCode(),
                            finalOldTime,
                            finalAppt.getAppointmentTime(),
                            magicLink);
                } else {
                    emailService.sendNewAppointmentNotification(
                            finalAppt.getEmail(),
                            finalAppt.getPatientName(),
                            finalAppt.getAppointmentCode(),
                            finalAppt.getAppointmentTime(),
                            finalAppt.getNotes(),
                            serviceNames,
                            magicLink);
                }
                log.info("✓ Update email sent to: " + finalAppt.getEmail());
            }, "updateInfo", finalAppt.getEmail());
        }

        return toResponse(appt);
    }

    // =========================================================
    // 7. HELPERS
    // =========================================================

    /**
     * Validate state machine chống nhảy ngược trạng thái.
     */
    private void validateTransition(Appointment.Status from, Appointment.Status to) {
        if (from == to) {
            return;
        }
        if (from == null) {
            return;
        }
        boolean allowed = switch (from) {
            case Pending -> to == Appointment.Status.Confirmed || to == Appointment.Status.Cancelled;
            case Confirmed -> to == Appointment.Status.CheckedIn
                    || to == Appointment.Status.Cancelled
                    || to == Appointment.Status.NoShow;
            case CheckedIn -> to == Appointment.Status.Completed;
            case Completed, Cancelled, NoShow -> false;
        };
        if (!allowed) {
            throw new IllegalArgumentException(
                    "Không thể chuyển trạng thái từ " + from + " sang " + to + " (vi phạm vòng đời lịch hẹn)");
        }
    }

    private void releaseSlot(Appointment appt) {
        if (appt.getTimeSlot() != null) {
            scheduleService.releaseSlot(appt.getTimeSlot().getSlotId());
        }
    }

    private DoctorTimeSlot reserveSlotIfAny(AppointmentRequest req) {
        if (req.timeSlotId() == null) {
            return null;
        }
        return scheduleService.bookSlot(req.timeSlotId());
    }

    private User resolveDoctor(UUID doctorId, DoctorTimeSlot slot) {
        if (slot != null && slot.getDoctor() != null) {
            return slot.getDoctor();
        }
        if (doctorId != null) {
            return userRepo.findById(doctorId)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bác sĩ với ID: " + doctorId));
        }
        return null;
    }

    private Set<com.example.demo.entity.Service> resolveServices(List<String> serviceIds) {
        Set<com.example.demo.entity.Service> result = new LinkedHashSet<>();
        if (serviceIds != null && !serviceIds.isEmpty()) {
            result.addAll(serviceRepo.findAllById(serviceIds));
        }
        return result;
    }

    private void recordHistory(Appointment appt, Appointment.Status oldStatus, Appointment.Status newStatus,
            String action, String oldValue, String newValue, String note, User changedBy) {
        historyRepo.save(AppointmentHistory.builder()
                .appointmentId(appt.getAppointmentId())
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .note(note)
                .changedBy(changedBy)
                .changedAt(LocalDateTime.now())
                .build());
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null
                || "anonymousUser".equals(authentication.getName())) {
            return null;
        }
        return userRepo.findByEmail(authentication.getName()).orElse(null);
    }

    /**
     * Safe email sending wrapper - catches all exceptions to prevent 500 errors
     */
    private void sendEmailSafely(Runnable emailTask, String operation, String email) {
        try {
            emailTask.run();
        } catch (Exception e) {
            // Log error but don't throw - email failure shouldn't break the operation
            log.error("⚠ Email sending failed for " + operation + " (email: " + email + ") - Error: " + e.getMessage());
        }
    }

    private List<String> prepareServiceNames(List<String> serviceIds) {
        List<String> serviceNames = new ArrayList<>();
        if (serviceIds != null && !serviceIds.isEmpty()) {
            serviceNames = serviceRepo.findAllById(serviceIds)
                    .stream()
                    .map(com.example.demo.entity.Service::getName)
                    .collect(Collectors.toList());
        }
        return serviceNames;
    }

    public AppointmentResponse toResponse(Appointment a) {
        String confirmedByName = a.getConfirmedBy() != null ? a.getConfirmedBy().getFullName() : null;

        List<String> serviceIdsList = new ArrayList<>();
        List<ServiceResponse> serviceResponses = new ArrayList<>();

        if (a.getServices() != null && !a.getServices().isEmpty()) {
            for (com.example.demo.entity.Service s : a.getServices()) {
                serviceIdsList.add(s.getServiceId());
                serviceResponses.add(new ServiceResponse(
                        s.getServiceId(),
                        s.getName(),
                        s.getDescription(),
                        s.getCategory() != null ? s.getCategory().getDisplayName() : null,
                        s.getPrice(),
                        s.getIsActive(),
                        s.getPhotoUrl()));
            }
        }

        return new AppointmentResponse(
                a.getAppointmentId(),
                a.getPatientName(),
                a.getPhone(),
                a.getEmail(),
                a.getAppointmentTime(),
                a.getStatus(),
                a.getAppointmentCode(),
                a.getNotes(),
                a.getQuickBook(),
                serviceIdsList,
                serviceResponses,
                a.getCreatedAt(),
                a.getConfirmedAt(),
                confirmedByName,
                a.getDoctor() != null ? a.getDoctor().getUserId() : null,
                a.getDoctor() != null ? a.getDoctor().getFullName() : null,
                a.getCancelReason(),
                a.getCancelledAt(),
                a.getCheckInAt(),
                a.getCompletedAt());
    }

    private String generateUniqueCode() {
        String code;
        int attempts = 0;
        do {
            code = CodeGenerator.generate(8);
            attempts++;
            if (attempts > 100)
                throw new IllegalStateException("Cannot generate unique code");
        } while (repo.findByAppointmentCode(code).isPresent());
        return code;
    }

    @Transactional
    public void sendDailyReminderEmails() {
        try {
            LocalDate tomorrow = LocalDate.now().plusDays(1);

            // Sử dụng phương thức mới để tối ưu truy vấn
            List<Appointment> tomorrowAppointments = repo.findByStatusAndAppointmentTimeDate(
                    Appointment.Status.Confirmed, tomorrow);

            int sentCount = 0;
            int failedCount = 0;

            for (Appointment appointment : tomorrowAppointments) {
                if (appointment.getEmail() != null && !appointment.getEmail().trim().isEmpty()) {
                    try {
                        emailService.sendAppointmentReminder(
                                appointment.getEmail(),
                                appointment.getPatientName(),
                                appointment.getAppointmentCode(),
                                appointment.getAppointmentTime());
                        sentCount++;

                        log.info("Đã gửi email nhắc nhở cho: " + appointment.getPatientName() +
                                " - Email: " + appointment.getEmail() +
                                " - Thời gian: " + appointment.getAppointmentTime());

                    } catch (Exception e) {
                        failedCount++;
                        log.error("Lỗi gửi email nhắc nhở cho: " + appointment.getPatientName() +
                                " - Lỗi: " + e.getMessage());
                    }
                }
            }

            log.info("Kết quả gửi email nhắc nhở: " +
                    "Thành công: " + sentCount + ", Thất bại: " + failedCount +
                    ", Tổng lịch hẹn: " + tomorrowAppointments.size());

        } catch (Exception e) {
            log.error("Lỗi trong quá trình gửi email nhắc nhở hàng loạt: " + e.getMessage());
        }
    }
}
