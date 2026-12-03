package com.example.demo.repository;

import com.example.demo.entity.DoctorTimeSlot;
import com.example.demo.entity.DoctorTimeSlot.SlotStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface DoctorTimeSlotRepository extends JpaRepository<DoctorTimeSlot, UUID> {

    List<DoctorTimeSlot> findByDoctor_UserIdAndSlotDateOrderByStartTimeAsc(UUID doctorId, LocalDate slotDate);

    boolean existsByDoctor_UserIdAndSlotDateAndStartTime(UUID doctorId, LocalDate slotDate, LocalTime startTime);

    /**
     * Cập nhật ATOMIC: chỉ chuyển AVAILABLE -> BOOKED nếu slot vẫn còn trống.
     * Trả về số dòng bị ảnh hưởng (0 nghĩa là slot đã bị người khác đặt).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DoctorTimeSlot s SET s.status = :booked, "
            + "s.bookedCount = s.bookedCount + 1, s.version = s.version + 1 "
            + "WHERE s.slotId = :slotId AND s.status = :available")
    int bookSlotAtomic(@Param("slotId") UUID slotId,
                       @Param("booked") SlotStatus booked,
                       @Param("available") SlotStatus available);

    /**
     * Giải phóng slot khi hủy lịch hẹn.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE DoctorTimeSlot s SET s.status = :available, "
            + "s.bookedCount = CASE WHEN s.bookedCount > 0 THEN s.bookedCount - 1 ELSE 0 END, "
            + "s.version = s.version + 1 "
            + "WHERE s.slotId = :slotId")
    int releaseSlot(@Param("slotId") UUID slotId,
                    @Param("available") SlotStatus available);
}
