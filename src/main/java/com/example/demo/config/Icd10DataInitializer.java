package com.example.demo.config;

import com.example.demo.entity.Icd10;
import com.example.demo.repository.Icd10Repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Nạp danh mục mã bệnh ICD-10 phổ biến ngoại trú khi khởi động (nếu danh mục còn trống).
 * Dữ liệu nguồn: classpath:icd10-seed.csv (định dạng: code|nameVi|chapter).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Icd10DataInitializer implements ApplicationRunner {

    private final Icd10Repository icd10Repository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (icd10Repository.count() > 0) {
                return;
            }
            ClassPathResource resource = new ClassPathResource("icd10-seed.csv");
            if (!resource.exists()) {
                log.warn("Không tìm thấy file icd10-seed.csv — bỏ qua nạp danh mục ICD-10");
                return;
            }

            List<Icd10> batch = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    String[] parts = line.split("\\|");
                    if (parts.length < 2) {
                        continue;
                    }
                    batch.add(Icd10.builder()
                            .code(parts[0].trim())
                            .nameVi(parts[1].trim())
                            .chapter(parts.length > 2 ? parts[2].trim() : null)
                            .isActive(true)
                            .build());
                }
            }

            icd10Repository.saveAll(batch);
            log.info("Đã nạp {} mã ICD-10 vào danh mục", batch.size());
        } catch (Exception e) {
            log.error("Lỗi nạp danh mục ICD-10: {}", e.getMessage());
        }
    }
}
