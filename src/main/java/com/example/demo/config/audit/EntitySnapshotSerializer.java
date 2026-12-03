package com.example.demo.config.audit;

import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Transient;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serialize entity thành JSON snapshot (Map) phục vụ Audit Log.
 *
 * Chỉ serialize các trường scalar (kiểu dữ liệu đơn giản) — bỏ qua toàn bộ
 * quan hệ @ManyToOne/@OneToMany/... để tránh kích hoạt lazy-loading và
 * tránh serialize đệ quy toàn bộ đồ thị entity.
 */
public final class EntitySnapshotSerializer {

    /** Cache danh sách field đã lọc theo class để tránh reflect lặp lại mỗi lần flush */
    private static final Map<Class<?>, List<Field>> FIELD_CACHE = new ConcurrentHashMap<>();

    private EntitySnapshotSerializer() {
    }

    /**
     * Tạo snapshot dạng Map (sau đó được Jackson ghi thành JSON).
     * Không bao giờ ném ngoại lệ — lỗi reflect sẽ bỏ qua field tương ứng.
     */
    public static Map<String, Object> snapshot(Object entity) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (entity == null) {
            return data;
        }
        for (Field field : auditableFields(entity.getClass())) {
            try {
                field.setAccessible(true);
                Object value = field.get(entity);
                data.put(field.getName(), normalize(value));
            } catch (Exception ignored) {
                // Không bao giờ để lỗi audit làm hỏng nghiệp vụ chính
            }
        }
        return data;
    }

    /** Lấy giá trị của trường @Id (UUID/String/Long) làm entity_id cho audit log */
    public static Object resolveId(Object entity) {
        if (entity == null) {
            return null;
        }
        Class<?> clazz = entity.getClass();
        while (clazz != null && clazz != Object.class) {
            for (Field field : clazz.getDeclaredFields()) {
                if (field.isAnnotationPresent(jakarta.persistence.Id.class)
                        || field.isAnnotationPresent(jakarta.persistence.EmbeddedId.class)) {
                    try {
                        field.setAccessible(true);
                        return field.get(entity);
                    } catch (Exception ignored) {
                        return null;
                    }
                }
            }
            clazz = clazz.getSuperclass();
        }
        return null;
    }

    private static List<Field> auditableFields(Class<?> clazz) {
        return FIELD_CACHE.computeIfAbsent(clazz, cls -> {
            List<Field> result = new ArrayList<>();
            Class<?> current = cls;
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (isAuditable(field)) {
                        result.add(field);
                    }
                }
                current = current.getSuperclass();
            }
            return result;
        });
    }

    private static boolean isAuditable(Field field) {
        int mods = field.getModifiers();
        if (Modifier.isStatic(mods) || Modifier.isTransient(mods)) {
            return false;
        }
        if (field.isAnnotationPresent(Transient.class)) {
            return false;
        }
        // Bỏ qua các quan hệ để tránh lazy-load và vòng lặp
        if (field.isAnnotationPresent(ManyToOne.class)
                || field.isAnnotationPresent(OneToMany.class)
                || field.isAnnotationPresent(ManyToMany.class)
                || field.isAnnotationPresent(OneToOne.class)) {
            return false;
        }
        return isSimpleType(field.getType());
    }

    private static boolean isSimpleType(Class<?> type) {
        return type.isPrimitive()
                || type.isEnum()
                || String.class.isAssignableFrom(type)
                || Boolean.class.isAssignableFrom(type)
                || Number.class.isAssignableFrom(type)
                || UUID.class.isAssignableFrom(type)
                || LocalDate.class.isAssignableFrom(type)
                || LocalDateTime.class.isAssignableFrom(type)
                || LocalTime.class.isAssignableFrom(type)
                || BigDecimal.class.isAssignableFrom(type)
                || java.util.Date.class.isAssignableFrom(type);
    }

    private static Object normalize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Enum<?> en) {
            return en.name();
        }
        if (value instanceof LocalDate || value instanceof LocalDateTime
                || value instanceof LocalTime || value instanceof java.util.Date) {
            return String.valueOf(value);
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof String
                || value instanceof UUID) {
            return value;
        }
        // Kiểu bất ngờ khác (collection scalar...) — chuyển chuỗi an toàn
        if (value instanceof Collection<?> collection) {
            return collection.stream().map(String::valueOf).toList();
        }
        return String.valueOf(value);
    }
}
