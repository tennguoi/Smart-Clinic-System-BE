package com.example.demo.repository;

import com.example.demo.entity.ClinicalOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ClinicalOrderRepository extends JpaRepository<ClinicalOrder, UUID> {

    /** Nạp kèm service + bác sĩ chỉ định để tránh N+1 khi list */
    @Query("""
            SELECT DISTINCT o FROM ClinicalOrder o
            LEFT JOIN FETCH o.service
            LEFT JOIN FETCH o.orderedBy
            LEFT JOIN FETCH o.performedBy
            WHERE (:recordId IS NULL OR o.medicalRecord.recordId = :recordId)
              AND (:queueId IS NULL OR o.queueId = :queueId)
              AND (:status IS NULL OR o.status = :status)
            ORDER BY o.createdAt DESC
            """)
    List<ClinicalOrder> findOrders(@Param("recordId") UUID recordId,
                                   @Param("queueId") UUID queueId,
                                   @Param("status") ClinicalOrder.OrderStatus status);

    long countByMedicalRecord_RecordIdAndStatus(UUID recordId, ClinicalOrder.OrderStatus status);
}
