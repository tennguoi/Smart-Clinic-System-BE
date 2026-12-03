package com.example.demo.controller.common;

import com.example.demo.entity.Icd10;
import com.example.demo.repository.Icd10Repository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Tra cứu danh mục mã bệnh ICD-10 (dùng cho autocomplete ở màn khám bệnh).
 */
@RestController
@RequestMapping("/api/icd10")
@RequiredArgsConstructor
public class PublicIcd10Controller {

    private final Icd10Repository icd10Repository;

    @GetMapping("/search")
    public ResponseEntity<List<Icd10>> search(
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        String keyword = q == null ? "" : q.trim();
        if (keyword.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(icd10Repository.search(keyword, PageRequest.of(0, Math.min(limit, 50))));
    }
}
