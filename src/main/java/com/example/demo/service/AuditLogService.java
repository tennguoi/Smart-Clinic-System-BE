package com.example.demo.service;

import com.example.demo.dto.AuditLogResponse;
import com.example.demo.entity.AuditLog;
import com.example.demo.entity.User;
import com.example.demo.repository.AuditLogRepository;
import com.example.demo.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ghi và tra cứu Audit Trail.
 *
 * Luồng ghi: các sự kiện do {@link com.example.demo.config.audit.AuditEntityListener}
 * đẩy vào được xếp hàng theo thread và CHỈ được lưu xuống DB sau khi transaction
 * nghiệp vụ commit thành công — đảm bảo không log các thao tác bị rollback,
 * không chiếm khóa bảng business, và không bao giờ làm hỏng luồng chính.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    /** Hàng đợi sự kiện audit theo thread (nạp trong transaction, xả sau commit) */
    private final ThreadLocal<List<AuditLog>> pendingLogs = ThreadLocal.withInitial(CopyOnWriteArrayList::new);

    /**
     * Nhận một sự kiện audit (do EntityListener gọi trong lúc flush).
     * Chỉ xếp hàng — việc ghi DB diễn ra ở afterCommit.
     */
    public void record(String entityType, String entityId, AuditLog.AuditAction action,
                       Map<String, Object> oldValue, Map<String, Object> newValue, String entityLabel) {
        try {
            UserIdentity actor = resolveCurrentUser();

            AuditLog auditLog = AuditLog.builder()
                    .entityType(entityType)
                    .entityId(entityId)
                    .entityLabel(entityLabel)
                    .action(action)
                    .performedBy(actor.id())
                    .performerName(actor.name())
                    .performerEmail(actor.email())
                    .oldValue(toJson(oldValue))
                    .newValue(toJson(newValue))
                    .clientIp(resolveClientIp())
                    .build();

            pendingLogs.get().add(auditLog);
            registerFlushHook();
        } catch (Exception e) {
            // Audit lỗi tuyệt đối không được làm hỏng nghiệp vụ chính
            log.warn("⚠️ Không thể xếp hàng audit log: {}", e.getMessage());
        }
    }

    /** Ghi log thủ công từ service layer (RESTORE/DELETE đặc biệt, hệ thống...) */
    public void logManual(String entityType, String entityId, AuditLog.AuditAction action,
                          String entityLabel, Object oldValue, Object newValue) {
        try {
            UserIdentity actor = resolveCurrentUser();
            AuditLog auditLog = AuditLog.builder()
                    .entityType(entityType)
                    .entityId(entityId)
                    .entityLabel(entityLabel)
                    .action(action)
                    .performedBy(actor.id())
                    .performerName(actor.name())
                    .performerEmail(actor.email())
                    .oldValue(toJson(oldValue))
                    .newValue(toJson(newValue))
                    .clientIp(resolveClientIp())
                    .build();
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                pendingLogs.get().add(auditLog);
                registerFlushHook();
            } else {
                auditLogRepository.save(auditLog);
            }
        } catch (Exception e) {
            log.warn("⚠️ Không thể ghi audit log (manual): {}", e.getMessage());
        }
    }

    /** Đăng ký hook: sau khi transaction commit → xả hàng đợi vào DB */
    private void registerFlushHook() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // Không có transaction (vd: luồng seeding) — ghi ngay
            flushPending();
            return;
        }
        boolean alreadyRegistered = TransactionSynchronizationManager.getSynchronizations().stream()
                .anyMatch(s -> s instanceof AuditFlushSynchronization);
        if (!alreadyRegistered) {
            TransactionSynchronizationManager.registerSynchronization(new AuditFlushSynchronization());
        }
    }

    private void flushPending() {
        List<AuditLog> logs = new ArrayList<>(pendingLogs.get());
        pendingLogs.get().clear();
        if (logs.isEmpty()) {
            return;
        }
        try {
            auditLogRepository.saveAll(logs);
            if (logs.size() > 1) {
                log.debug("📝 Đã ghi {} bản ghi audit log", logs.size());
            }
        } catch (Exception e) {
            log.error("💥 Lỗi khi lưu audit log: {}", e.getMessage(), e);
        } finally {
            pendingLogs.remove();
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private record UserIdentity(UUID id, String name, String email) {
    }

    /** Xác định người thực hiện từ SecurityContext */
    private UserIdentity resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return new UserIdentity(null, "SYSTEM", null);
        }
        String email = auth.getName();
        if (email == null || email.isBlank()) {
            return new UserIdentity(null, "SYSTEM", null);
        }
        try {
            // entityManager.getReference không phù hợp ở đây vì cần full name;
            // findByEmail là query nhẹ theo unique index.
            User user = userRepository.findByEmail(email).orElse(null);
            if (user != null) {
                return new UserIdentity(user.getUserId(), user.getFullName(), user.getEmail());
            }
        } catch (Exception e) {
            log.debug("Audit: không tra cứu được user {}: {}", email, e.getMessage());
        }
        return new UserIdentity(null, email, email);
    }

    private String resolveClientIp() {
        try {
            jakarta.servlet.http.HttpServletRequest request =
                    ((org.springframework.web.context.request.ServletRequestAttributes)
                            org.springframework.web.context.request.RequestContextHolder
                                    .currentRequestAttributes()).getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        } catch (Exception e) {
            return null;
        }
    }

    /** Hook xả log sau commit */
    private class AuditFlushSynchronization implements TransactionSynchronization {
        @Override
        public void afterCommit() {
            flushPending();
        }

        @Override
        public void afterCompletion(int status) {
            if (STATUS_ROLLED_BACK == status || STATUS_UNKNOWN == status) {
                // Rollback → hủy log để không ghi nhận thao tác chưa xảy ra
                pendingLogs.get().clear();
                pendingLogs.remove();
            }
        }
    }

    // ==================== Tra cứu ====================

    public Page<AuditLogResponse> search(String entityType, AuditLog.AuditAction action,
                                         UUID performedBy, LocalDateTime fromDate, LocalDateTime toDate,
                                         String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return auditLogRepository
                .search(entityType, action, performedBy, fromDate, toDate,
                        (keyword == null || keyword.isBlank()) ? null : keyword.trim(), pageable)
                .map(this::toResponse);
    }

    public AuditLogResponse toResponse(AuditLog auditLog) {
        return AuditLogResponse.builder()
                .auditId(auditLog.getAuditId())
                .entityType(auditLog.getEntityType())
                .entityId(auditLog.getEntityId())
                .entityLabel(auditLog.getEntityLabel())
                .action(auditLog.getAction() != null ? auditLog.getAction().name() : null)
                .performedBy(auditLog.getPerformedBy())
                .performerName(auditLog.getPerformerName())
                .performerEmail(auditLog.getPerformerEmail())
                .oldValue(auditLog.getOldValue())
                .newValue(auditLog.getNewValue())
                .clientIp(auditLog.getClientIp())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }
}
