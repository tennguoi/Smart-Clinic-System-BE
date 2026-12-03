package com.example.demo.exception;

/**
 * Ném ra khi cố chỉnh sửa hồ sơ bệnh án đã được ký số / khóa (SIGNED / LOCKED).
 * GlobalExceptionHandler sẽ map thành HTTP 409 Conflict.
 */
public class RecordLockedException extends RuntimeException {
    public RecordLockedException(String message) {
        super(message);
    }
}
