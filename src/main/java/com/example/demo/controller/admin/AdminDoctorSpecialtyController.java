package com.example.demo.controller.admin;

import com.example.demo.dto.AssignSpecialtiesRequest;
import com.example.demo.dto.SpecialtyResponse;
import com.example.demo.service.SpecialtyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Gán chuyên khoa cho bác sĩ (Admin).
 */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDoctorSpecialtyController {

    private final SpecialtyService specialtyService;

    @PostMapping("/{userId}/specialties")
    public ResponseEntity<List<SpecialtyResponse>> assign(
            @PathVariable UUID userId,
            @RequestBody AssignSpecialtiesRequest request) {
        return ResponseEntity.ok(
                specialtyService.assignSpecialtiesToDoctor(userId, request.specialtyIds()));
    }
}
