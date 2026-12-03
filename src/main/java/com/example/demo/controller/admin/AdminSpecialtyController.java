package com.example.demo.controller.admin;

import com.example.demo.dto.SpecialtyRequest;
import com.example.demo.dto.SpecialtyResponse;
import com.example.demo.service.SpecialtyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/specialties")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminSpecialtyController {

    private final SpecialtyService specialtyService;

    @GetMapping
    public ResponseEntity<List<SpecialtyResponse>> list() {
        return ResponseEntity.ok(specialtyService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SpecialtyResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(specialtyService.getById(id));
    }

    @PostMapping
    public ResponseEntity<SpecialtyResponse> create(@Valid @RequestBody SpecialtyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(specialtyService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SpecialtyResponse> update(@PathVariable UUID id,
                                                    @Valid @RequestBody SpecialtyRequest request) {
        return ResponseEntity.ok(specialtyService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        specialtyService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
