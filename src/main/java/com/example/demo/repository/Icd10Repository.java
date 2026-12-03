package com.example.demo.repository;

import com.example.demo.entity.Icd10;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface Icd10Repository extends JpaRepository<Icd10, String> {

    boolean existsByCodeAndIsActiveTrue(String code);

    @Query("SELECT i FROM Icd10 i WHERE i.isActive = true AND ("
            + "LOWER(i.code) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(i.nameVi) LIKE LOWER(CONCAT('%', :q, '%'))) "
            + "ORDER BY i.code ASC")
    List<Icd10> search(@Param("q") String q, Pageable pageable);
}
