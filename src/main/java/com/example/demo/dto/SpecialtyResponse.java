package com.example.demo.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record SpecialtyResponse(
        UUID specialtyId,
        String name,
        String code,
        String description,
        Boolean isActive,
        LocalDateTime createdAt
) {
}
