package com.example.demo.dto;

import com.example.demo.entity.Appointment.Status;

public record AppointmentStatusRequest(
        Status status,
        String cancelReason
) {
}
