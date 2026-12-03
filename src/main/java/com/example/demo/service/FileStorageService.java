package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    @Value("${file.upload-dir:uploads/photos}")
    private String uploadDir;

    public String savePhoto(MultipartFile file) {
        if (file.isEmpty()) {
            throw new RuntimeException("File rỗng");
        }

        // Kiểm tra định dạng file
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new RuntimeException("Chỉ chấp nhận file ảnh");
        }

        try {
            // Tạo thư mục nếu chưa tồn tại
            Path uploadPath = Paths.get(uploadDir);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            // Tạo tên file unique
            String originalFilename = file.getOriginalFilename();
            String extension = originalFilename != null && originalFilename.contains(".")
                    ? originalFilename.substring(originalFilename.lastIndexOf("."))
                    : ".jpg";
            String filename = UUID.randomUUID().toString() + extension;

            // Lưu file
            Path filePath = uploadPath.resolve(filename);
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            // Trả về đường dẫn
            return "/uploads/photos/" + filename;
        } catch (IOException e) {
            throw new RuntimeException("Không thể lưu file: " + e.getMessage());
        }
    }

    public void deletePhoto(String photoUrl) {
        if (photoUrl == null || photoUrl.isEmpty()) {
            return;
        }
        try {
            // Lấy tên file từ URL
            String filename = photoUrl.substring(photoUrl.lastIndexOf("/") + 1);
            Path filePath = Paths.get(uploadDir).resolve(filename);
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            // Log lỗi nhưng không throw exception
            log.error("Không thể xóa file: " + e.getMessage());
        }
    }

    /** Giới hạn dung lượng file kết quả CLS (Task 3.3): 15MB */
    private static final long MAX_CLINICAL_FILE_SIZE = 15L * 1024 * 1024;

    /** MIME type cho phép: PDF + ảnh y tế */
    private static final java.util.Set<String> ALLOWED_CLINICAL_TYPES = java.util.Set.of(
            "application/pdf", "image/jpeg", "image/jpg", "image/png");

    /**
     * Lưu file kết quả cận lâm sàng (PDF, JPG, PNG ≤ 15MB) — Task 3.3.
     * File nằm dưới thư mục uploads/clinical, truy cập qua /uploads/clinical/<file>.
     */
    public String saveClinicalFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File rỗng hoặc không tồn tại");
        }
        if (file.getSize() > MAX_CLINICAL_FILE_SIZE) {
            throw new IllegalArgumentException("File vượt quá 15MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CLINICAL_TYPES.contains(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Chỉ chấp nhận file PDF, JPG hoặc PNG");
        }

        try {
            Path uploadPath = Paths.get("uploads", "clinical");
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }
            String originalFilename = file.getOriginalFilename();
            String extension = originalFilename != null && originalFilename.contains(".")
                    ? originalFilename.substring(originalFilename.lastIndexOf("."))
                    : contentType.toLowerCase().contains("pdf") ? ".pdf" : ".jpg";
            String filename = UUID.randomUUID().toString() + extension;

            Path filePath = uploadPath.resolve(filename);
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);
            return "/uploads/clinical/" + filename;
        } catch (IOException e) {
            throw new RuntimeException("Không thể lưu file: " + e.getMessage(), e);
        }
    }
}