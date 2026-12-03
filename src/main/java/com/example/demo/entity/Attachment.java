package com.example.demo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Tệp đính kèm kết quả cận lâm sàng (PDF xét nghiệm, ảnh X-Quang, siêu âm...) — Task 3.3.
 * Giới hạn: PDF/JPG/PNG, dung lượng ≤ 15MB.
 */
@Entity
@Table(name = "attachments", indexes = {
        @Index(name = "idx_attachment_order", columnList = "order_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Attachment {

    /** Giới hạn dung lượng file (bytes) */
    public static final long MAX_FILE_SIZE = 15L * 1024 * 1024;

    @Id
    @Column(name = "attachment_id", nullable = false, updatable = false, length = 36)
    private UUID attachmentId;

    /** Chỉ định CLS mà file thuộc về */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private ClinicalOrder clinicalOrder;

    /** URL truy cập file (qua static resource /uploads/**) */
    @Column(name = "file_url", nullable = false, length = 500)
    private String fileUrl;

    /** Tên file gốc khi người dùng tải lên */
    @Column(name = "file_name", length = 255)
    private String fileName;

    /** MIME type: application/pdf, image/jpeg, image/png */
    @Column(name = "file_type", length = 100)
    private String fileType;

    @Column(name = "file_size")
    private Long fileSize;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @PrePersist
    void prePersist() {
        if (attachmentId == null) {
            attachmentId = UUID.randomUUID();
        }
        if (uploadedAt == null) {
            uploadedAt = LocalDateTime.now();
        }
    }
}
