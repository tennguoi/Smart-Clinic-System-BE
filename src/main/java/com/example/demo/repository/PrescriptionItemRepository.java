package com.example.demo.repository;

import com.example.demo.entity.PrescriptionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PrescriptionItemRepository extends JpaRepository<PrescriptionItem, UUID> {
    List<PrescriptionItem> findByPrescription_PrescriptionId(UUID prescriptionId);

    void deleteByPrescription_PrescriptionId(UUID prescriptionId);
}
