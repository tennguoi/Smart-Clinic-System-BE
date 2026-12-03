package com.example.demo.repository;

import com.example.demo.entity.DoctorSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DoctorScheduleRepository extends JpaRepository<DoctorSchedule, UUID> {
    List<DoctorSchedule> findByDoctor_UserIdOrderByDayOfWeekAscStartTimeAsc(UUID doctorId);

    List<DoctorSchedule> findByDoctor_UserIdAndIsActiveTrueAndDayOfWeek(UUID doctorId, Integer dayOfWeek);
}
