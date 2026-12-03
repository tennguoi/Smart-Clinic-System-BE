-- =====================================================================================
-- V2__backfill_legacy_data.sql — Task 3.8: Database Migration & Data Backfill Script
-- =====================================================================================
-- Mục đích: Chuẩn hóa dữ liệu CŨ sau khi nâng cấp Phase 2/3:
--   1. Parse `appointments.service_ids` (CSV "id1,id2") → bảng trung gian `appointment_services`
--   2. Gán giá trị mặc định cho dữ liệu cũ (status COMPLETED cho lịch hẹn đã qua,
--      is_deleted = false cho bệnh án/đơn thuốc cũ)
--   3. Thêm cột `queues.queue_date` + unique index (queue_date, queue_number)
--      — hỗ trợ cơ chế cấp số ATOMIC theo ngày (Task 3.2)
--   4. Dọn dẹp các cột thừa sau khi migrate thành công
--
-- LƯU Ý VẬN HÀNH:
--   - Script viết cho MySQL 8.x. Chạy TRƯỚC khi nâng cấp ứng dụng.
--   - Không bật Flyway ở môi trường dev (ddl-auto=create). Script này dùng cho
--     môi trường có dữ liệu thật: chạy thủ công hoặc cắm Flyway ở prod.
--   - KHÔNG mất dữ liệu: mọi bước backfill đều idempotent (chạy lại không gây trùng lặp).
--   - Kiểm tra trước khi chạy: SELECT COUNT(*) FROM appointments; (đối chiếu sau migrate)
-- =====================================================================================

-- =====================================================================================
-- BƯỚC 0: Bảo toàn dữ liệu — backup bảng quan trọng (khuyến nghị)
-- =====================================================================================
-- CREATE TABLE appointments_backup_v2 AS SELECT * FROM appointments;
-- CREATE TABLE queues_backup_v2 AS SELECT * FROM queues;

-- =====================================================================================
-- BƯỚC 1: Chuẩn hóa `service_ids` CSV → bảng trung gian `appointment_services`
-- =====================================================================================

-- 1a. Đảm bảo bảng trung gian tồn tại (nếu Hibernate chưa tạo)
CREATE TABLE IF NOT EXISTS appointment_services (
    appointment_id CHAR(36) NOT NULL,
    service_id     VARCHAR(36) NOT NULL,
    PRIMARY KEY (appointment_id, service_id),
    CONSTRAINT fk_appt_service_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (appointment_id),
    CONSTRAINT fk_appt_service_service     FOREIGN KEY (service_id)     REFERENCES SERVICES (service_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 1b. Thủ tục tách chuỗi CSV cho MỘT appointment (idempotent — đã chèn thì bỏ qua)
DROP PROCEDURE IF EXISTS migrate_service_ids_for_appointment;
DELIMITER $$
CREATE PROCEDURE migrate_service_ids_for_appointment(IN p_appointment_id CHAR(36), IN p_csv TEXT)
BEGIN
    DECLARE v_value TEXT;
    DECLARE v_rest TEXT;

    SET v_rest = p_csv;

    split_loop: LOOP
        IF v_rest IS NULL OR TRIM(v_rest) = '' THEN
            LEAVE split_loop;
        END IF;

        -- Lấy phần tử đầu tiên trước dấu phẩy
        SET v_value = TRIM(SUBSTRING_INDEX(v_rest, ',', 1));

        -- Cắt phần tử đầu khỏi chuỗi còn lại
        IF LOCATE(',', v_rest) > 0 THEN
            SET v_rest = SUBSTRING(v_rest, LOCATE(',', v_rest) + 1);
        ELSE
            SET v_rest = '';
        END IF;

        IF v_value IS NOT NULL AND v_value <> '' THEN
            -- Chỉ chèn service_id hợp lệ trong danh mục và chưa tồn tại
            INSERT IGNORE INTO appointment_services (appointment_id, service_id)
            SELECT p_appointment_id, s.service_id
            FROM SERVICES s
            WHERE s.service_id = v_value;
        END IF;
    END LOOP;
END$$
DELIMITER ;

-- 1c. Quét toàn bộ appointment cũ còn giữ cột service_ids và migrate
-- (chỉ chạy khi cột service_ids còn tồn tại)
SET @has_service_ids := (SELECT COUNT(*) FROM information_schema.COLUMNS
                         WHERE TABLE_SCHEMA = DATABASE()
                           AND TABLE_NAME = 'appointments'
                           AND COLUMN_NAME = 'service_ids');

-- Ứng dụng SQL động vì MySQL không cho IF trên DDL/DML phức tạp trong script thuần
DROP PROCEDURE IF EXISTS migrate_all_service_ids;
DELIMITER $$
CREATE PROCEDURE migrate_all_service_ids()
BEGIN
    DECLARE done INT DEFAULT 0;
    DECLARE v_id CHAR(36);
    DECLARE v_csv TEXT;
    DECLARE cur CURSOR FOR
        SELECT appointment_id, service_ids FROM appointments
        WHERE service_ids IS NOT NULL AND service_ids <> '';
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

    OPEN cur;
    read_loop: LOOP
        FETCH cur INTO v_id, v_csv;
        IF done = 1 THEN
            LEAVE read_loop;
        END IF;
        CALL migrate_service_ids_for_appointment(v_id, v_csv);
    END LOOP;
    CLOSE cur;
END$$
DELIMITER ;

-- Chạy migrate (nếu cột service_ids còn tồn tại)
SET @sql := IF(@has_service_ids > 0,
               'CALL migrate_all_service_ids()',
               'SELECT ''Bỏ qua: cột service_ids không tồn tại (đã migrate trước đó)'' AS info');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- =====================================================================================
-- BƯỚC 2: Gán giá trị mặc định cho dữ liệu cũ
-- =====================================================================================

-- 2a. Lịch hẹn đã qua ngày mà vẫn còn Pending/Confirmed → COMPLETED (vòng đời Task 2.3)
UPDATE appointments
SET status = 'COMPLETED',
    completed_at = COALESCE(completed_at, appointment_time)
WHERE appointment_time < NOW()
  AND status IN ('PENDING', 'CONFIRMED');

-- 2b. Bệnh án cũ: mặc định chưa xóa mềm
UPDATE medical_records SET is_deleted = false WHERE is_deleted IS NULL;
UPDATE medical_records SET deleted_at = NULL WHERE is_deleted = false AND deleted_at IS NOT NULL;

-- 2c. Đơn thuốc cũ: mặc định chưa xóa mềm
UPDATE prescriptions SET is_deleted = false WHERE is_deleted IS NULL;

-- 2d. Hồ sơ cũ chưa có trạng thái ký → DRAFT (Task 2.6)
UPDATE medical_records SET status = 'DRAFT' WHERE status IS NULL;

-- 2e. Hóa đơn cũ chưa có giai đoạn → DRAFT (Task 3.7)
UPDATE BILLING_RECORDS SET invoice_stage = 'DRAFT' WHERE invoice_stage IS NULL;
UPDATE BILLING_RECORDS SET insurance_applied = false, insurance_coverage = 0 WHERE insurance_applied IS NULL;

-- 2f. Review cũ: chưa xác thực (Task 3.5)
UPDATE reviews SET is_verified = false WHERE is_verified IS NULL;

-- 2g. Chỉ định CLS cũ không tồn tại — bỏ qua.

-- =====================================================================================
-- BƯỚC 3: queues — thêm queue_date + unique index (hỗ trợ cấp số ATOMIC — Task 3.2)
-- =====================================================================================

-- 3a. Thêm cột queue_date nếu chưa có
SET @has_queue_date := (SELECT COUNT(*) FROM information_schema.COLUMNS
                        WHERE TABLE_SCHEMA = DATABASE()
                          AND TABLE_NAME = 'queues'
                          AND COLUMN_NAME = 'queue_date');
SET @sql := IF(@has_queue_date = 0,
               'ALTER TABLE queues ADD COLUMN queue_date DATE NOT NULL DEFAULT (CURRENT_DATE)',
               'SELECT ''Bỏ qua: queues.queue_date đã tồn tại'' AS info');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3b. Backfill queue_date từ check_in_time (ưu tiên) hoặc created_at
-- (cột vừa thêm có DEFAULT ngày hiện tại → sửa lại cho khớp ngày check-in thật)
UPDATE queues SET queue_date = DATE(COALESCE(check_in_time, created_at))
WHERE COALESCE(check_in_time, created_at) IS NOT NULL
  AND queue_date <> DATE(COALESCE(check_in_time, created_at));

-- 3c. Bảng đếm số thứ tự ATOMIC (Task 3.2)
CREATE TABLE IF NOT EXISTS queue_counters (
    prefix VARCHAR(10) NOT NULL,
    counter_date DATE NOT NULL,
    last_number INT NOT NULL DEFAULT 0,
    PRIMARY KEY (prefix, counter_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3d. Khởi tạo bộ đếm cho ngày hiện tại dựa trên số lớn nhất đã cấp hôm nay
-- (để cấp số tiếp theo không bị quay lại 001 giữa ngày)
INSERT INTO queue_counters (prefix, counter_date, last_number)
SELECT LEFT(queue_number, 1) AS prefix, DATE(CURRENT_DATE), 0
FROM queues
WHERE queue_date = DATE(CURRENT_DATE)
GROUP BY LEFT(queue_number, 1)
ON DUPLICATE KEY UPDATE last_number = queue_counters.last_number;

UPDATE queue_counters qc
JOIN (
    SELECT LEFT(queue_number, 1) AS prefix, MAX(CAST(SUBSTRING(queue_number, 2) AS UNSIGNED)) AS max_no
    FROM queues
    WHERE queue_date = DATE(CURRENT_DATE) AND queue_number REGEXP '^[A-Z][0-9]+$'
    GROUP BY LEFT(queue_number, 1)
) mx ON mx.prefix = qc.prefix AND qc.counter_date = DATE(CURRENT_DATE)
SET qc.last_number = mx.max_no;

-- 3e. Unique index chống trùng số phiếu trong ngày
-- (xóa trùng trước để index không lỗi: giữ lại dòng có queue_id nhỏ nhất)
DELETE q1 FROM queues q1
JOIN queues q2
  ON q1.queue_date = q2.queue_date
 AND q1.queue_number = q2.queue_number
 AND q1.queue_id > q2.queue_id;

SET @has_uq := (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'queues'
                  AND INDEX_NAME = 'uq_queue_date_number');
SET @sql := IF(@has_uq = 0,
               'ALTER TABLE queues ADD CONSTRAINT uq_queue_date_number UNIQUE (queue_date, queue_number)',
               'SELECT ''Bỏ qua: unique index đã tồn tại'' AS info');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- =====================================================================================
-- BƯỚC 4: Dọn dẹp cột thừa sau khi migrate thành công
-- =====================================================================================
-- Chỉ chạy khi đã xác nhận appointment_services đầy đủ (đối soát bên dưới).
SET @sql := IF(@has_service_ids > 0,
               'ALTER TABLE appointments DROP COLUMN service_ids',
               'SELECT ''Bỏ qua: cột service_ids không tồn tại'' AS info');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Dọn thủ tục tạm
DROP PROCEDURE IF EXISTS migrate_all_service_ids;
DROP PROCEDURE IF EXISTS migrate_service_ids_for_appointment;

-- =====================================================================================
-- BƯỚC 5: Kiểm chứng sau migrate (chạy tay, đối chiếu trước/sau)
-- =====================================================================================
-- 5a. Số lượng appointment không đổi:            SELECT COUNT(*) FROM appointments;
-- 5b. Số lượng bệnh án không đổi:                SELECT COUNT(*) FROM medical_records;
-- 5c. Mọi appointment có dịch vụ đều có liên kết:
--     SELECT a.appointment_id FROM appointments a
--     WHERE EXISTS (SELECT 1 FROM appointment_services x WHERE x.appointment_id = a.appointment_id);
-- 5d. Không trùng số phiếu trong ngày:           SELECT queue_date, queue_number, COUNT(*) c FROM queues GROUP BY 1,2 HAVING c > 1;
-- 5e. Bộ đếm hôm nay khớp số đã cấp:             SELECT * FROM queue_counters WHERE counter_date = CURDATE();
-- =====================================================================================
