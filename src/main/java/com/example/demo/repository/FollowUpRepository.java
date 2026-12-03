package com.example.demo.repository;

import com.example.demo.entity.FollowUp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FollowUpRepository extends JpaRepository<FollowUp, UUID> {

    Optional<FollowUp> findByMedicalRecordId(UUID medicalRecordId);

    boolean existsByMedicalRecordId(UUID medicalRecordId);

    /** Danh sách hẹn tái khám cần nhắc: trong khoảng [from, to], chưa gửi nhắc, còn hiệu lực */
    List<FollowUp> findByFollowUpDateBetweenAndReminderSentFalseAndStatus(
            LocalDate from, LocalDate to, FollowUp.FollowUpStatus status);

    List<FollowUp> findByDoctorIdOrderByFollowUpDateAsc(UUID doctorId);

    List<FollowUp> findByPatientIdOrderByFollowUpDateAsc(UUID patientId);
}
