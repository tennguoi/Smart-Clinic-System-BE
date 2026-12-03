package com.example.demo.dto.doctor;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DoctorPublicResponse {
    private UUID userId;
    private String fullName;
    private String email;
    private String phone;
    private String photoUrl;
    private String bio;
    private Integer experienceYears;
    private String specialization; // Có thể thêm field này nếu cần

    @Builder.Default
    private List<String> specialties = new ArrayList<>(); // Tên các chuyên khoa (Task 2.1)

    @Builder.Default
    private List<UUID> specialtyIds = new ArrayList<>();
}
