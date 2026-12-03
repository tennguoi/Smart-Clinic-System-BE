package com.example.demo.controller.common;

import com.example.demo.dto.MedicineResponse;
import com.example.demo.service.MedicineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/medicines")
@RequiredArgsConstructor
public class PublicMedicineController {

    private final MedicineService medicineService;

    @GetMapping("/search")
    public ResponseEntity<List<MedicineResponse>> search(
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        return ResponseEntity.ok(medicineService.search(q, limit));
    }
}
