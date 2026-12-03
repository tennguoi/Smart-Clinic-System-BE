package com.example.demo.exception;

/**
 * Ném ra khi dữ liệu vi phạm ràng buộc duy nhất / xung đột trạng thái.
 * GlobalExceptionHandler sẽ map thành HTTP 409 Conflict.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
