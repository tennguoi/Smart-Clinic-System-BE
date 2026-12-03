package com.example.demo.repository;

import com.example.demo.entity.Specialty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SpecialtyRepository extends JpaRepository<Specialty, UUID> {
    Optional<Specialty> findByName(String name);

    Optional<Specialty> findByCode(String code);

    boolean existsByName(String name);

    boolean existsByCode(String code);

    boolean existsByNameAndSpecialtyIdNot(String name, UUID specialtyId);

    boolean existsByCodeAndSpecialtyIdNot(String code, UUID specialtyId);

    List<Specialty> findAllByIsActiveTrueOrderByNameAsc();

    List<Specialty> findAllByOrderByNameAsc();
}
