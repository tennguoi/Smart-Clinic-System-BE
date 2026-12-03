package com.example.demo.service;

import com.example.demo.dto.FollowUpRequest;
import com.example.demo.dto.FollowUpResponse;
import com.example.demo.entity.FollowUp;
import com.example.demo.entity.MedicalRecord;
import com.example.demo.entity.Patient;
import com.example.demo.entity.Queue;
import com.example.demo.entity.User;
import com.example.demo.repository.FollowUpRepository;
import com.example.demo.repository.MedicalRecordRepository;
import com.example.demo.repository.PatientRepository;
import com.example.demo.repository.QueueRepository;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Hẹn tái khám & nhắc nhở tự động (Task 3.6).
 * Cron chạy 07:00 hằng ngày: quét các hẹn tái khám còn 3 ngày tới chưa nhắc → gửi email.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FollowUpService {

    /** Số ngày trước ngày tái khám để gửi email nhắc */
    private static final int REMINDER_LEAD_DAYS = 3;

    private final FollowUpRepository followUpRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final QueueRepository queueRepository;
    private final EmailService emailService;

    // ==================== TẠO / CẬP NHẬT HẸN TÁI KHÁM ====================

    @Transactional
    public FollowUpResponse create(FollowUpRequest request, User doctor) {
        if (request.followUpDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Ngày tái khám phải là ngày hiện tại hoặc tương lai");
        }

        MedicalRecord record = resolveRecord(request);

        // Một hồ sơ chỉ có MỘT hẹn tái khám → cập nhật nếu đã tồn tại
        FollowUp followUp = followUpRepository.findByMedicalRecordId(record.getRecordId())
                .orElseGet(() -> FollowUp.builder().medicalRecordId(record.getRecordId()).build());

        followUp.setPatientId(record.getPatient() != null
                ? record.getPatient().getPatientId()
                : resolvePatientIdFromQueue(record.getQueueId()));
        followUp.setDoctorId(record.getDoctor() != null ? record.getDoctor().getUserId() : doctor.getUserId());
        followUp.setFollowUpDate(request.followUpDate());
        followUp.setReason(request.reason());
        followUp.setStatus(FollowUp.FollowUpStatus.SCHEDULED);
        followUp.setReminderSent(false);
        followUp.setReminderSentAt(null);

        return toResponse(followUpRepository.save(followUp));
    }

    /**
     * Tự động đồng bộ hẹn tái khám khi bác sĩ KÝ hồ sơ (record.followUpDate != null).
     * Gọi từ MedicalRecordService.sign() / completeExamination().
     */
    @Transactional
    public void syncFromRecord(MedicalRecord record) {
        if (record.getFollowUpDate() == null || record.getPatient() == null) {
            return;
        }
        try {
            FollowUp followUp = followUpRepository.findByMedicalRecordId(record.getRecordId())
                    .orElseGet(() -> FollowUp.builder().medicalRecordId(record.getRecordId()).build());

            followUp.setPatientId(record.getPatient().getPatientId());
            followUp.setDoctorId(record.getDoctor() != null ? record.getDoctor().getUserId() : null);
            followUp.setFollowUpDate(record.getFollowUpDate());
            followUp.setReason(record.getTreatmentNotes());
            followUp.setStatus(FollowUp.FollowUpStatus.SCHEDULED);
            followUp.setReminderSent(false);

            followUpRepository.save(followUp);
            log.info("📅 Đã đồng bộ hẹn tái khám {} cho hồ sơ {}", record.getFollowUpDate(), record.getRecordId());
        } catch (Exception e) {
            log.warn("⚠️ Không đồng bộ được hẹn tái khám: {}", e.getMessage());
        }
    }

    // ==================== TRA CỨU ====================

    @Transactional(readOnly = true)
    public List<FollowUpResponse> listMine(User doctor) {
        return followUpRepository.findByDoctorIdOrderByFollowUpDateAsc(doctor.getUserId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FollowUpResponse> listByPatient(UUID patientId) {
        return followUpRepository.findByPatientIdOrderByFollowUpDateAsc(patientId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FollowUpResponse cancel(UUID followUpId) {
        FollowUp followUp = followUpRepository.findById(followUpId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hẹn tái khám"));
        followUp.setStatus(FollowUp.FollowUpStatus.CANCELLED);
        return toResponse(followUpRepository.save(followUp));
    }

    // ==================== CRON NHẮC NHỞ ====================

    /**
     * 07:00 hằng ngày: gửi email nhắc cho các hẹn tái khám trong 3 ngày tới,
     * chưa gửi nhắc và còn ở trạng thái SCHEDULED.
     */
    @Scheduled(cron = "0 0 7 * * *")
    @Transactional
    public void sendFollowUpReminders() {
        LocalDate today = LocalDate.now();
        LocalDate until = today.plusDays(REMINDER_LEAD_DAYS);

        List<FollowUp> dueFollowUps = followUpRepository
                .findByFollowUpDateBetweenAndReminderSentFalseAndStatus(
                        today, until, FollowUp.FollowUpStatus.SCHEDULED);

        log.info("⏰ Cron nhắc tái khám: tìm thấy {} hẹn cần nhắc ({} → {})", dueFollowUps.size(), today, until);

        for (FollowUp followUp : dueFollowUps) {
            try {
                if (sendReminderEmail(followUp)) {
                    followUp.setReminderSent(true);
                    followUp.setReminderSentAt(java.time.LocalDateTime.now());
                    followUp.setStatus(FollowUp.FollowUpStatus.REMINDED);
                    followUpRepository.save(followUp);
                }
            } catch (Exception e) {
                log.error("💥 Lỗi gửi email nhắc tái khám {}: {}", followUp.getFollowUpId(), e.getMessage());
            }
        }
    }

    private boolean sendReminderEmail(FollowUp followUp) {
        Patient patient = patientRepository.findById(followUp.getPatientId()).orElse(null);
        if (patient == null || patient.getEmail() == null || patient.getEmail().isBlank()) {
            log.warn("⚠️ Bệnh nhân {} không có email — bỏ qua nhắc tái khám", followUp.getPatientId());
            return false;
        }
        User doctor = followUp.getDoctorId() != null
                ? userRepository.findById(followUp.getDoctorId()).orElse(null)
                : null;
        emailService.sendFollowUpReminder(
                patient.getEmail(),
                patient.getFullName(),
                followUp.getFollowUpDate(),
                followUp.getReason(),
                doctor != null ? doctor.getFullName() : null);
        return true;
    }

    // ==================== HELPERS ====================

    private MedicalRecord resolveRecord(FollowUpRequest request) {
        if (request.recordId() != null) {
            return medicalRecordRepository.findById(request.recordId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ: " + request.recordId()));
        }
        if (request.queueId() != null) {
            return medicalRecordRepository.findByQueueId(request.queueId())
                    .orElseThrow(() -> new RuntimeException("Chưa có hồ sơ cho lượt khám: " + request.queueId()));
        }
        throw new IllegalArgumentException("Cần cung cấp recordId hoặc queueId");
    }

    private UUID resolvePatientIdFromQueue(UUID queueId) {
        if (queueId == null) {
            throw new IllegalArgumentException("Hồ sơ chưa liên kết bệnh nhân");
        }
        Queue queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lượt khám: " + queueId));
        return queue.getPatient().getPatientId();
    }

    private FollowUpResponse toResponse(FollowUp followUp) {
        Patient patient = followUp.getPatientId() != null
                ? patientRepository.findById(followUp.getPatientId()).orElse(null)
                : null;
        User doctor = followUp.getDoctorId() != null
                ? userRepository.findById(followUp.getDoctorId()).orElse(null)
                : null;

        return new FollowUpResponse(
                followUp.getFollowUpId(),
                followUp.getMedicalRecordId(),
                followUp.getPatientId(),
                patient != null ? patient.getFullName() : null,
                patient != null ? patient.getPhone() : null,
                followUp.getDoctorId(),
                doctor != null ? doctor.getFullName() : null,
                followUp.getFollowUpDate(),
                followUp.getReason(),
                followUp.getStatus() != null ? followUp.getStatus().name() : null,
                followUp.getStatus() != null ? followUp.getStatus().getLabel() : null,
                followUp.getReminderSent(),
                followUp.getCreatedAt());
    }
}
