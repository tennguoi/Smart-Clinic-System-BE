package com.example.demo.service;

import com.example.demo.dto.SpecialtyRequest;
import com.example.demo.dto.SpecialtyResponse;
import com.example.demo.dto.doctor.DoctorSimpleResponse;
import com.example.demo.entity.Specialty;
import com.example.demo.entity.User;
import com.example.demo.entity.UserRole;
import com.example.demo.exception.ConflictException;
import com.example.demo.repository.SpecialtyRepository;
import com.example.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SpecialtyService {

    private final SpecialtyRepository specialtyRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<SpecialtyResponse> listActive() {
        return specialtyRepository.findAllByIsActiveTrueOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SpecialtyResponse> listAll() {
        return specialtyRepository.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public SpecialtyResponse getById(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public SpecialtyResponse create(SpecialtyRequest request) {
        String name = request.name().trim();
        String code = request.code().trim().toUpperCase();
        if (specialtyRepository.existsByName(name)) {
            throw new ConflictException("Chuyên khoa với tên \"" + name + "\" đã tồn tại");
        }
        if (specialtyRepository.existsByCode(code)) {
            throw new ConflictException("Mã chuyên khoa \"" + code + "\" đã tồn tại");
        }

        Specialty specialty = Specialty.builder()
                .name(name)
                .code(code)
                .description(request.description())
                .isActive(request.isActive() == null ? true : request.isActive())
                .build();
        return toResponse(specialtyRepository.save(specialty));
    }

    @Transactional
    public SpecialtyResponse update(UUID id, SpecialtyRequest request) {
        Specialty specialty = find(id);
        String name = request.name().trim();
        String code = request.code().trim().toUpperCase();

        if (specialtyRepository.existsByNameAndSpecialtyIdNot(name, id)) {
            throw new ConflictException("Chuyên khoa với tên \"" + name + "\" đã tồn tại");
        }
        if (specialtyRepository.existsByCodeAndSpecialtyIdNot(code, id)) {
            throw new ConflictException("Mã chuyên khoa \"" + code + "\" đã tồn tại");
        }

        specialty.setName(name);
        specialty.setCode(code);
        specialty.setDescription(request.description());
        if (request.isActive() != null) {
            specialty.setIsActive(request.isActive());
        }
        return toResponse(specialtyRepository.save(specialty));
    }

    @Transactional
    public void delete(UUID id) {
        Specialty specialty = find(id);
        specialty.setIsActive(false);
        specialtyRepository.save(specialty);
    }

    @Transactional(readOnly = true)
    public List<DoctorSimpleResponse> getDoctorsBySpecialty(UUID specialtyId) {
        find(specialtyId);
        List<DoctorSimpleResponse> result = new ArrayList<>();
        for (User user : userRepository.findBySpecialtyId(specialtyId)) {
            if (isDoctor(user)) {
                result.add(DoctorSimpleResponse.builder()
                        .doctorId(user.getUserId())
                        .fullName(user.getFullName())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .build());
            }
        }
        return result;
    }

    @Transactional
    public List<SpecialtyResponse> assignSpecialtiesToDoctor(UUID userId, List<UUID> specialtyIds) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng với ID: " + userId));
        if (!isDoctor(user)) {
            throw new IllegalArgumentException("Người dùng được gán chuyên khoa phải có vai trò bác sĩ (BAC_SI)");
        }

        List<Specialty> specialties = new ArrayList<>();
        if (specialtyIds != null) {
            for (UUID sid : specialtyIds) {
                specialties.add(find(sid));
            }
        }
        user.setSpecialties(specialties);
        userRepository.save(user);

        return specialties.stream().map(this::toResponse).toList();
    }

    // ===================== Helpers =====================

    private Specialty find(UUID id) {
        return specialtyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy chuyên khoa với ID: " + id));
    }

    private boolean isDoctor(User user) {
        if (user.getUserRoles() == null) {
            return false;
        }
        for (UserRole ur : user.getUserRoles()) {
            if (ur.getRole() != null && ur.getRole().getName() != null
                    && ur.getRole().getName().toUpperCase().contains("BAC_SI")) {
                return true;
            }
        }
        return false;
    }

    private SpecialtyResponse toResponse(Specialty s) {
        return new SpecialtyResponse(
                s.getSpecialtyId(), s.getName(), s.getCode(), s.getDescription(), s.getIsActive(), s.getCreatedAt());
    }
}
