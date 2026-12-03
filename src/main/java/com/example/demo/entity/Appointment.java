package com.example.demo.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.GenericGenerator;

import com.example.demo.config.audit.AuditEntityListener;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@EntityListeners(AuditEntityListener.class)
@Table(name = "appointments", indexes = {
        @Index(name = "idx_appointment_code", columnList = "appointment_code", unique = true),
        @Index(name = "idx_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Appointment {

    @Id
    @GeneratedValue(generator = "UUID")
    @GenericGenerator(name = "UUID", strategy = "org.hibernate.id.UUIDGenerator")
    @Column(name = "appointment_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private UUID appointmentId;

    @Column(name = "patient_name", nullable = false)
    private String patientName;

    @Column(name = "phone", nullable = false)
    private String phone;

    @Column(name = "email")
    private String email;

    @Column(name = "dob")
    private LocalDate dob;

    @Column(name = "id_number", length = 20)
    private String idNumber;

    @Column(name = "appointment_time", nullable = false)
    private LocalDateTime appointmentTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private Status status;

    @Column(name = "appointment_code", unique = true, length = 64)
    private String appointmentCode;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    // ===== Dịch vụ đăng ký (ManyToMany chuẩn hóa, thay cho serviceIds CSV) =====
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "appointment_services",
            joinColumns = @JoinColumn(name = "appointment_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    @Builder.Default
    private Set<Service> services = new LinkedHashSet<>();

    // ===== Bác sĩ phụ trách + khung giờ (chống overbooking) =====
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id")
    private User doctor;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "time_slot_id", unique = true)
    private DoctorTimeSlot timeSlot;

    @Column(name = "quick_book")
    private Boolean quickBook;

    @Column(name = "reminder_sent")
    private Boolean reminderSent;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "confirmed_by")
    private User confirmedBy;

    // ===== Vòng đời 6 trạng thái =====
    @Column(name = "cancel_reason", columnDefinition = "TEXT")
    private String cancelReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "check_in_at")
    private LocalDateTime checkInAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    public enum Status {
        Pending, Confirmed, CheckedIn, Completed, Cancelled, NoShow
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (status == null) status = Status.Pending;
        if (quickBook == null) quickBook = true;
        if (reminderSent == null) reminderSent = false;
    }
}
