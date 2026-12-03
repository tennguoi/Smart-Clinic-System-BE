package com.example.demo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLogResponse {
    private UUID auditId;
    private String entityType;
    private String entityId;
    private String entityLabel;
    private String action;          // CREATE | UPDATE | DELETE | RESTORE
    private UUID performedBy;
    private String performerName;
    private String performerEmail;
    private String oldValue;        // JSON string snapshot trước thay đổi
    private String newValue;        // JSON string snapshot sau thay đổi
    private String clientIp;
    private LocalDateTime createdAt;
}
