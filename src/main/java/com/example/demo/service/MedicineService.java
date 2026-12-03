package com.example.demo.service;

import com.example.demo.dto.MedicineRequest;
import com.example.demo.dto.MedicineResponse;
import com.example.demo.entity.Medicine;
import com.example.demo.exception.ConflictException;
import com.example.demo.repository.MedicineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MedicineService {

    private final MedicineRepository medicineRepository;

    @Transactional(readOnly = true)
    public List<MedicineResponse> search(String q, int limit) {
        if (q == null || q.trim().isEmpty()) {
            return List.of();
        }
        return medicineRepository.search(q.trim(), PageRequest.of(0, Math.min(limit, 50))).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MedicineResponse> listAll() {
        return medicineRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public MedicineResponse create(MedicineRequest request) {
        if (request.code() != null && !request.code().isBlank()
                && medicineRepository.existsByCode(request.code().trim().toUpperCase())) {
            throw new ConflictException("Mã thuốc \"" + request.code() + "\" đã tồn tại");
        }
        Medicine medicine = Medicine.builder()
                .code(request.code() != null && !request.code().isBlank()
                        ? request.code().trim().toUpperCase() : null)
                .name(request.name().trim())
                .genericName(request.genericName())
                .unit(request.unit())
                .dosageForm(request.dosageForm())
                .price(request.price())
                .isActive(request.isActive() == null ? true : request.isActive())
                .build();
        return toResponse(medicineRepository.save(medicine));
    }

    @Transactional
    public MedicineResponse update(UUID id, MedicineRequest request) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thuốc với ID: " + id));
        if (request.name() != null && !request.name().isBlank()) {
            medicine.setName(request.name().trim());
        }
        if (request.genericName() != null) {
            medicine.setGenericName(request.genericName());
        }
        if (request.unit() != null) {
            medicine.setUnit(request.unit());
        }
        if (request.dosageForm() != null) {
            medicine.setDosageForm(request.dosageForm());
        }
        if (request.price() != null) {
            medicine.setPrice(request.price());
        }
        if (request.isActive() != null) {
            medicine.setIsActive(request.isActive());
        }
        return toResponse(medicineRepository.save(medicine));
    }

    @Transactional
    public void delete(UUID id) {
        Medicine medicine = medicineRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thuốc với ID: " + id));
        medicine.setIsActive(false);
        medicineRepository.save(medicine);
    }

    private MedicineResponse toResponse(Medicine m) {
        return new MedicineResponse(m.getMedicineId(), m.getCode(), m.getName(), m.getGenericName(),
                m.getUnit(), m.getDosageForm(), m.getPrice(), m.getIsActive());
    }
}
