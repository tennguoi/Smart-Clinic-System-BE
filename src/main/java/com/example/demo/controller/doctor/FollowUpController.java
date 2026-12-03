package com.example.demo.controller.doctor;

import com.example.demo.dto.FollowUpRequest;
import com.example.demo.dto.FollowUpResponse;
import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.FollowUpService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * API Hẹn tái khám (Task 3.6) — quyền BÁC SĨ / ADMIN.
 */
@RestController
@RequestMapping("/api/doctor/follow-ups")
@PreAuthorize("hasAnyRole('BAC_SI', 'ADMIN')")
@RequiredArgsConstructor
public class FollowUpController {

    private final FollowUpService followUpService;
    private final UserRepository userRepository;

    /** Tạo / cập nhật hẹn tái khám cho hồ sơ */
    @PostMapping
    public ResponseEntity<FollowUpResponse> create(@Valid @RequestBody FollowUpRequest request) {
        User doctor = getCurrentUser();
        if (doctor == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(followUpService.create(request, doctor));
    }

    /** Danh sách hẹn tái khám của bác sĩ hiện tại */
    @GetMapping
    public ResponseEntity<List<FollowUpResponse>> listMine() {
        User doctor = getCurrentUser();
        if (doctor == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(followUpService.listMine(doctor));
    }

    /** Danh sách hẹn tái khám của một bệnh nhân */
    @GetMapping("/patient/{patientId}")
    public ResponseEntity<List<FollowUpResponse>> listByPatient(@PathVariable UUID patientId) {
        return ResponseEntity.ok(followUpService.listByPatient(patientId));
    }

    /** Hủy hẹn tái khám */
    @PutMapping("/{followUpId}/cancel")
    public ResponseEntity<FollowUpResponse> cancel(@PathVariable UUID followUpId) {
        return ResponseEntity.ok(followUpService.cancel(followUpId));
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElse(null);
    }
}
