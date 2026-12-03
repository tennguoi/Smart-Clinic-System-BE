package com.example.demo.repository;

import com.example.demo.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    /**
     * Tra cứu audit log với bộ lọc: loại thực thể, hành động, người thực hiện, khoảng ngày.
     * Tất cả điều kiện đều tùy chọn (null = bỏ qua).
     */
    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:entityType IS NULL OR a.entityType = :entityType)
              AND (:action IS NULL OR a.action = :action)
              AND (:performedBy IS NULL OR a.performedBy = :performedBy)
              AND (:fromDate IS NULL OR a.createdAt >= :fromDate)
              AND (:toDate IS NULL OR a.createdAt <= :toDate)
              AND (:keyword IS NULL OR LOWER(a.entityLabel) LIKE LOWER(CONCAT('%', :keyword, '%'))
                               OR LOWER(a.performerName) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<AuditLog> search(@Param("entityType") String entityType,
                          @Param("action") AuditLog.AuditAction action,
                          @Param("performedBy") UUID performedBy,
                          @Param("fromDate") LocalDateTime fromDate,
                          @Param("toDate") LocalDateTime toDate,
                          @Param("keyword") String keyword,
                          Pageable pageable);
}
