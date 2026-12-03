package com.example.demo.repository;

import com.example.demo.entity.QueueCounter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface QueueCounterRepository extends JpaRepository<QueueCounter, QueueCounter.QueueCounterId> {

    /**
     * Cấp số nguyên tử: tăng last_number lên 1 trong MỘT câu lệnh SQL.
     *
     * INSERT ... ON DUPLICATE KEY UPDATE là câu lệnh nguyên tử của InnoDB:
     * khi nhiều tiếp tân cấp số đồng thời, các transaction được xếp hàng chờ
     * khóa dòng (row lock) nên không bao giờ sinh trùng số.
     * Sang ngày mới (counter_date mới) → insert hàng mới với last_number = 1 → tự reset.
     *
     * LƯU Ý: bắt buộc gọi trong transaction, sau đó đọc getLastNumber(...) ngay
     * để lấy số vừa cấp (transaction luôn đọc được thay đổi của chính nó).
     */
    @Modifying
    @Query(value = """
            INSERT INTO queue_counters (prefix, counter_date, last_number)
            VALUES (:prefix, :counterDate, 1)
            ON DUPLICATE KEY UPDATE last_number = last_number + 1
            """, nativeQuery = true)
    void upsertCounter(@Param("prefix") String prefix, @Param("counterDate") LocalDate counterDate);

    /** Đọc số thứ tự hiện tại của bộ đếm (gọi ngay sau upsertCounter trong cùng transaction) */
    @Query(value = """
            SELECT last_number FROM queue_counters
            WHERE prefix = :prefix AND counter_date = :counterDate
            """, nativeQuery = true)
    Integer getLastNumber(@Param("prefix") String prefix, @Param("counterDate") LocalDate counterDate);
}
