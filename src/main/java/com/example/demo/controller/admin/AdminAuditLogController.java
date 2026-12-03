package com.example.demo.controller.admin;

import com.example.demo.dto.AuditLogResponse;
import com.example.demo.entity.AuditLog;
import com.example.demo.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * API tra cứu Audit Trail — chỉ dành cho ADMIN.
 * Hỗ trợ phân trang + lọc theo loại thực thể, hành động, người thực hiện, khoảng ngày, từ khóa.
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    public ResponseEntity<Page<AuditLogResponse>> search(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID performedBy,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        AuditLog.AuditAction actionEnum = null;
        if (action != null && !action.isBlank()) {
            try {
                actionEnum = AuditLog.AuditAction.valueOf(action.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // Action không hợp lệ → bỏ qua filter action
            }
        }

        // Nếu client chỉ truyền ngày (không có giờ) → mở rộng cuối ngày
        LocalDateTime toInclusive = to;
        if (to != null && to.toLocalTime().equals(LocalDateTime.MIN.toLocalTime())) {
            toInclusive = to.plusDays(1).minusNanos(1);
        }

        return ResponseEntity.ok(auditLogService.search(
                entityType, actionEnum, performedBy, from, toInclusive, keyword, page, size));
    }
}
