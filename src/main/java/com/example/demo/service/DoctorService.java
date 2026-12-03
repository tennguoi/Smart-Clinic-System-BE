package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.example.demo.dto.doctor.DoctorResponse;
import com.example.demo.entity.User;
import com.example.demo.entity.UserRole;
import com.example.demo.repository.UserRoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class DoctorService {

    private static final Logger log = LoggerFactory.getLogger(DoctorService.class);

    @Autowired
    private UserRoleRepository userRoleRepository;

    public List<DoctorResponse> getAllDoctors() {
        List<UserRole> doctorUserRoles = userRoleRepository.findByRoleName("bac_si");
        log.info("Found " + doctorUserRoles.size() + " doctor user roles");

        List<DoctorResponse> doctors = doctorUserRoles.stream()
                .map(UserRole::getUser)
                .filter(user -> {
                    // Sửa từ isActive thành isVerified theo cấu trúc bảng User
                    boolean isVerified = user.getIsVerified() != null && user.getIsVerified();
                    if (!isVerified) {
                        log.info("Filtered out unverified user: " + user.getEmail());
                    }
                    return isVerified;
                })
                .map(this::buildDoctorListItemResponse)
                .collect(Collectors.toList());

        log.info("Returning " + doctors.size() + " verified doctors");
        return doctors;
    }

    private DoctorResponse buildDoctorListItemResponse(User user) {
        return DoctorResponse.builder()
                .doctorId(user.getUserId())
                .fullName(user.getFullName())
                .photoUrl(user.getPhotoUrl())
                .bio(user.getBio())
                .experienceYears(user.getExperienceYears())
                .gender(user.getGender() != null ? user.getGender().name() : null)
                .email(user.getEmail())
                .phone(user.getPhone())
                .address(user.getAddress())
                .dob(user.getDob())
                .build();
    }
}