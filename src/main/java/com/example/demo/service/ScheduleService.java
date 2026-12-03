package com.example.demo.service;

import com.example.demo.dto.ScheduleRequest;
import com.example.demo.dto.ScheduleResponse;
import com.example.demo.dto.TimeSlotResponse;
import com.example.demo.entity.DoctorSchedule;
import com.example.demo.entity.DoctorTimeSlot;
import com.example.demo.entity.DoctorTimeSlot.SlotStatus;
import com.example.demo.entity.User;
import com.example.demo.exception.SlotAlreadyBookedException;
import com.example.demo.repository.DoctorScheduleRepository;
import com.example.demo.repository.DoctorTimeSlotRepository;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ScheduleService {

    private final DoctorScheduleRepository scheduleRepository;
    private final DoctorTimeSlotRepository timeSlotRepository;
    private final UserRepository userRepository;

    // ===================== CA TRỰC =====================

    @Transactional
    public ScheduleResponse createSchedule(ScheduleRequest request) {
        UUID doctorId = request.doctorId();
        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bác sĩ với ID: " + doctorId));

        if (!request.endTime().isAfter(request.startTime())) {
            throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu");
        }

        DoctorSchedule schedule = DoctorSchedule.builder()
                .doctor(doctor)
                .dayOfWeek(request.dayOfWeek())
                .startTime(request.startTime())
                .endTime(request.endTime())
                .slotDuration(request.slotDuration() != null ? request.slotDuration() : 30)
                .maxPatients(request.maxPatients() != null ? request.maxPatients() : 1)
                .isActive(request.isActive() == null ? true : request.isActive())
                .build();
        return toResponse(scheduleRepository.save(schedule));
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> listSchedules(UUID doctorId) {
        return scheduleRepository.findByDoctor_UserIdOrderByDayOfWeekAscStartTimeAsc(doctorId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteSchedule(UUID scheduleId) {
        DoctorSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy ca trực với ID: " + scheduleId));
        scheduleRepository.delete(schedule);
    }

    // ===================== KHUNG GIỜ =====================

    /**
     * Sinh khung giờ cho một ngày cụ thể (nếu chưa có) dựa trên các ca trực đang hoạt động.
     */
    @Transactional
    public List<DoctorTimeSlot> ensureSlotsForDate(UUID doctorId, LocalDate date) {
        int dow = date.getDayOfWeek().getValue();
        List<DoctorSchedule> schedules = scheduleRepository
                .findByDoctor_UserIdAndIsActiveTrueAndDayOfWeek(doctorId, dow);

        if (!schedules.isEmpty()) {
            User doctor = userRepository.findById(doctorId)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy bác sĩ với ID: " + doctorId));

            for (DoctorSchedule sc : schedules) {
                int duration = sc.getSlotDuration() != null && sc.getSlotDuration() > 0 ? sc.getSlotDuration() : 30;
                LocalTime cursor = sc.getStartTime();
                while (!cursor.plusMinutes(duration).isAfter(sc.getEndTime())) {
                    LocalTime end = cursor.plusMinutes(duration);
                    LocalTime slotStart = cursor;
                    if (!timeSlotRepository.existsByDoctor_UserIdAndSlotDateAndStartTime(doctorId, date, slotStart)) {
                        try {
                            timeSlotRepository.saveAndFlush(DoctorTimeSlot.builder()
                                    .doctor(doctor)
                                    .schedule(sc)
                                    .slotDate(date)
                                    .startTime(slotStart)
                                    .endTime(end)
                                    .status(SlotStatus.AVAILABLE)
                                    .maxPatients(sc.getMaxPatients() != null ? sc.getMaxPatients() : 1)
                                    .bookedCount(0)
                                    .build());
                        } catch (DataIntegrityViolationException ex) {
                            // Đã bị tiến trình đồng thời tạo trước đó → bỏ qua
                        }
                    }
                    cursor = end;
                }
            }
        }

        return timeSlotRepository.findByDoctor_UserIdAndSlotDateOrderByStartTimeAsc(doctorId, date);
    }

    @Transactional
    public List<TimeSlotResponse> getAvailableSlots(UUID doctorId, LocalDate date) {
        return ensureSlotsForDate(doctorId, date).stream()
                .map(this::toSlotResponse)
                .toList();
    }

    /**
     * Giữ chỗ khung giờ bằng cập nhật ATOMIC. Ném SlotAlreadyBookedException nếu đã bị đặt.
     */
    @Transactional
    public DoctorTimeSlot bookSlot(UUID slotId) {
        DoctorTimeSlot slot = timeSlotRepository.findById(slotId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy khung giờ với ID: " + slotId));

        int updated = timeSlotRepository.bookSlotAtomic(slotId, SlotStatus.BOOKED, SlotStatus.AVAILABLE);
        if (updated == 0) {
            throw new SlotAlreadyBookedException("Khung giờ này vừa có người đặt, vui lòng chọn khung giờ khác");
        }
        return timeSlotRepository.findById(slotId).orElse(slot);
    }

    @Transactional
    public void releaseSlot(UUID slotId) {
        if (slotId != null) {
            timeSlotRepository.releaseSlot(slotId, SlotStatus.AVAILABLE);
        }
    }

    // ===================== Helpers =====================

    private ScheduleResponse toResponse(DoctorSchedule s) {
        return new ScheduleResponse(
                s.getScheduleId(),
                s.getDoctor() != null ? s.getDoctor().getUserId() : null,
                s.getDoctor() != null ? s.getDoctor().getFullName() : null,
                s.getDayOfWeek(),
                s.getStartTime(),
                s.getEndTime(),
                s.getSlotDuration(),
                s.getMaxPatients(),
                s.getIsActive());
    }

    private TimeSlotResponse toSlotResponse(DoctorTimeSlot slot) {
        return new TimeSlotResponse(
                slot.getSlotId(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getStatus() != null ? slot.getStatus().name() : SlotStatus.AVAILABLE.name(),
                slot.getVersion());
    }
}
