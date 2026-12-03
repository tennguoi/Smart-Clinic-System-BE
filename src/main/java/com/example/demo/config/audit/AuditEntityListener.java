package com.example.demo.config.audit;

import com.example.demo.entity.AuditLog;
import com.example.demo.service.AuditLogService;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JPA EntityListener tự động ghi Audit Trail cho các entity được gắn
 * {@code @EntityListeners(AuditEntityListener.class)}.
 *
 * Cơ chế:
 * - {@code @PostLoad}: lưu snapshot trạng thái ban đầu vào bộ nhớ đệm (LRU) → dùng làm old_value.
 * - {@code @PostPersist}: ghi log CREATE.
 * - {@code @PreUpdate}: so sánh snapshot cũ/mới → ghi UPDATE, hoặc DELETE/RESTORE
 *   khi trường isDeleted đảo cờ (soft-delete).
 * - {@code @PreRemove}/{@code @PostRemove}: ghi log DELETE (xóa cứng).
 *
 * Toàn bộ thao tác ghi log được xếp hàng và chỉ lưu xuống DB SAU KHI transaction
 * nghiệp vụ commit thành công (xem {@link AuditLogService}), và không bao giờ
 * làm gián đoạn nghiệp vụ chính.
 */
@Slf4j
public class AuditEntityListener {

    /** Bộ nhớ đệm snapshot old-state (LRU, giới hạn để tránh rò rỉ bộ nhớ) */
    private static final int MAX_SNAPSHOTS = 10_000;
    private static final Map<String, Map<String, Object>> LOADED_SNAPSHOTS =
            new LinkedHashMap<>(1024, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Map<String, Object>> eldest) {
                    return size() > MAX_SNAPSHOTS;
                }
            };

    @PostLoad
    public void afterLoad(Object entity) {
        try {
            String key = snapshotKey(entity);
            if (key != null) {
                synchronized (LOADED_SNAPSHOTS) {
                    LOADED_SNAPSHOTS.put(key, EntitySnapshotSerializer.snapshot(entity));
                }
            }
        } catch (Exception e) {
            log.debug("Audit @PostLoad skip: {}", e.getMessage());
        }
    }

    @PostPersist
    public void afterCreate(Object entity) {
        enqueue(entity, AuditLog.AuditAction.CREATE, null, EntitySnapshotSerializer.snapshot(entity));
    }

    @PreRemove
    public void beforeRemove(Object entity) {
        enqueue(entity, AuditLog.AuditAction.DELETE,
                loadSnapshot(entity), EntitySnapshotSerializer.snapshot(entity));
    }

    @PreUpdate
    public void beforeUpdate(Object entity) {
        try {
            Map<String, Object> newSnapshot = EntitySnapshotSerializer.snapshot(entity);
            Map<String, Object> oldSnapshot = loadSnapshot(entity);

            AuditLog.AuditAction action = detectAction(oldSnapshot, newSnapshot);
            enqueue(entity, action, oldSnapshot, newSnapshot);
        } catch (Exception e) {
            log.debug("Audit @PreUpdate skip: {}", e.getMessage());
        }
    }

    @PostRemove
    public void afterRemove(Object entity) {
        // Không làm gì thêm — log DELETE đã ghi ở @PreRemove
    }

    private void enqueue(Object entity, AuditLog.AuditAction action,
                         Map<String, Object> oldSnapshot, Map<String, Object> newSnapshot) {
        try {
            Object id = EntitySnapshotSerializer.resolveId(entity);
            if (id == null) {
                return;
            }
            AuditLogService auditService = SpringContextBridge.getBean(AuditLogService.class);
            if (auditService == null) {
                return; // Context chưa sẵn sàng (vd: seeding lúc startup) — bỏ qua an toàn
            }
            String entityType = entity.getClass().getSimpleName().toUpperCase();
            auditService.record(entityType, String.valueOf(id), action,
                    oldSnapshot, newSnapshot, resolveLabel(newSnapshot != null && !newSnapshot.isEmpty()
                            ? newSnapshot : oldSnapshot));
        } catch (Exception e) {
            log.debug("Audit enqueue skip: {}", e.getMessage());
        }
    }

    private Map<String, Object> loadSnapshot(Object entity) {
        String key = snapshotKey(entity);
        if (key == null) {
            return null;
        }
        synchronized (LOADED_SNAPSHOTS) {
            return LOADED_SNAPSHOTS.remove(key);
        }
    }

    private String snapshotKey(Object entity) {
        Object id = EntitySnapshotSerializer.resolveId(entity);
        if (id == null) {
            return null;
        }
        return entity.getClass().getSimpleName() + ":" + id;
    }

    /**
     * Phân loại hành động: soft-delete (isDeleted false→true) = DELETE,
     * khôi phục (true→false) = RESTORE, còn lại = UPDATE.
     */
    private AuditLog.AuditAction detectAction(Map<String, Object> oldSnapshot, Map<String, Object> newSnapshot) {
        Boolean oldDeleted = readDeletedFlag(oldSnapshot);
        Boolean newDeleted = readDeletedFlag(newSnapshot);
        if (Boolean.FALSE.equals(oldDeleted) && Boolean.TRUE.equals(newDeleted)) {
            return AuditLog.AuditAction.DELETE;
        }
        if (Boolean.TRUE.equals(oldDeleted) && Boolean.FALSE.equals(newDeleted)) {
            return AuditLog.AuditAction.RESTORE;
        }
        return AuditLog.AuditAction.UPDATE;
    }

    private Boolean readDeletedFlag(Map<String, Object> snapshot) {
        if (snapshot == null) {
            return null;
        }
        Object flag = snapshot.containsKey("isDeleted") ? snapshot.get("isDeleted") : snapshot.get("deleted");
        return flag instanceof Boolean b ? b : null;
    }

    /** Chọn nhãn hiển thị thân thiện từ snapshot */
    private String resolveLabel(Map<String, Object> snapshot) {
        if (snapshot == null) {
            return null;
        }
        String[] candidateFields = {"patientName", "fullName", "name", "medicineName",
                "invoiceCode", "appointmentCode", "code", "queueNumber", "serviceCode"};
        for (String field : candidateFields) {
            Object value = snapshot.get(field);
            if (value != null && !String.valueOf(value).isBlank()) {
                String label = String.valueOf(value);
                return label.length() > 200 ? label.substring(0, 200) : label;
            }
        }
        return null;
    }
}
