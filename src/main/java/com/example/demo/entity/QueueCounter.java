package com.example.demo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * Bảng đếm số thứ tự hàng chờ ATOMIC (Task 3.2).
 *
 * - Khóa chính kép (prefix, counter_date): mỗi ngày mỗi loại phiếu có một bộ đếm riêng.
 * - Số phiếu được cấp bằng câu UPDATE nguyên tử (INSERT ... ON DUPLICATE KEY UPDATE),
 *   đảm bảo 2 tiếp tân cấp số cùng lúc không bao giờ sinh trùng số.
 * - Tự động reset về 001 mỗi khi sang ngày mới (counter_date mới = hàng mới).
 *
 * Định dạng số phiếu: {prefix}{3 chữ số}, vd A001 (check-in từ lịch hẹn), N001 (vãng lai).
 */
@Entity
@Table(name = "queue_counters")
@IdClass(QueueCounter.QueueCounterId.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class QueueCounter {

    @Id
    @Column(name = "prefix", length = 10, nullable = false)
    private String prefix;

    @Id
    @Column(name = "counter_date", nullable = false)
    private LocalDate counterDate;

    @Column(name = "last_number", nullable = false)
    private Integer lastNumber;

    /** Khóa chính kép cho bảng đếm */
    @NoArgsConstructor
    @AllArgsConstructor
    @Data
    public static class QueueCounterId implements Serializable {
        private String prefix;
        private LocalDate counterDate;
    }
}
