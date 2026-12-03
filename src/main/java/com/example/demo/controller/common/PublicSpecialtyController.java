package com.example.demo.controller.common;

import com.example.demo.dto.SpecialtyResponse;
import com.example.demo.dto.doctor.DoctorSimpleResponse;
import com.example.demo.service.SpecialtyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Danh mục chuyên khoa công khai cho bệnh nhân chọn khi đặt lịch.
 */
@RestController
@RequestMapping("/api/specialties")
@RequiredArgsConstructor
public class PublicSpecialtyController {

    private final SpecialtyService specialtyService;

    @GetMapping
    public ResponseEntity<List<SpecialtyResponse>> list() {
        return ResponseEntity.ok(specialtyService.listActive());
    }

    @GetMapping("/{id}/doctors")
    public ResponseEntity<List<DoctorSimpleResponse>> doctors(@PathVariable UUID id) {
        return ResponseEntity.ok(specialtyService.getDoctorsBySpecialty(id));
    }
}
