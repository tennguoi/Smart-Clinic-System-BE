package com.example.demo.repository;

import com.example.demo.entity.Medicine;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MedicineRepository extends JpaRepository<Medicine, UUID> {
    Optional<Medicine> findByCode(String code);

    boolean existsByCode(String code);

    @Query("SELECT m FROM Medicine m WHERE m.isActive = true AND ("
            + "LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(m.genericName) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(m.code) LIKE LOWER(CONCAT('%', :q, '%'))) "
            + "ORDER BY m.name ASC")
    List<Medicine> search(@Param("q") String q, Pageable pageable);
}
