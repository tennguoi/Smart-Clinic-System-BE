package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SpecialtyRequest(
        @NotBlank(message = "Tên chuyên khoa không được để trống")
        @Size(min = 2, max = 150, message = "Tên chuyên khoa phải có độ dài từ 2 đến 150 ký tự")
        String name,

        @NotBlank(message = "Mã chuyên khoa không được để trống")
        @Size(max = 50, message = "Mã chuyên khoa tối đa 50 ký tự")
        String code,

        @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
        String description,

        Boolean isActive
) {
}
