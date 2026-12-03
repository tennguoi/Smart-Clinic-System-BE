package com.example.demo.dto;

import java.util.List;

/**
 * DTO cho màn hình hiển thị hàng chờ công khai (TV / màn hình chính ở sảnh).
 *
 * API: GET /api/public/display/queue (không cần đăng nhập).
 *
 * Nguyên tắc dữ liệu công khai:
 * - CHỈ trả về số thứ tự, phòng khám, bác sĩ, mức ưu tiên.
 * - Tên bệnh nhân được CHE một phần ở tầng service (vd "Nguyễn Văn An" -> "Nguyễn A.").
 * - KHÔNG bao giờ trả SĐT, địa chỉ, ngày sinh, CCCD, BHYT.
 */
public record PublicQueueDisplayDTO(
        List<ServingEntry> nowServing,
        List<WaitingEntry> waiting,
        long waitingCount
) {

    /** Số đang được khám: kèm phòng + bác sĩ + tên đã che để bệnh nhân đối chiếu */
    public record ServingEntry(
            String queueNumber,
            String roomName,
            String doctorName,
            String maskedPatientName,
            String priority
    ) {}

    /** Số đang chờ: chỉ số phiếu + mức ưu tiên, không kèm thông tin cá nhân */
    public record WaitingEntry(
            String queueNumber,
            String priority
    ) {}
}
