package com.example.demo.exception;

/**
 * Ném ra khi khung giờ khám vừa bị người khác đặt trước (race condition / overbooking).
 * GlobalExceptionHandler sẽ map thành HTTP 409 Conflict.
 */
public class SlotAlreadyBookedException extends RuntimeException {
    public SlotAlreadyBookedException(String message) {
        super(message);
    }
}
