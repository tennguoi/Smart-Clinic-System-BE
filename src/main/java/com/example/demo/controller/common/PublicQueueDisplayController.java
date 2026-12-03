package com.example.demo.controller.common;

import com.example.demo.dto.GenericResponse;
import com.example.demo.dto.PublicQueueDisplayDTO;
import com.example.demo.service.QueueService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ConcurrentHashMap;

/**
 * API cho màn hình TV / màn hình chính ở sảnh hiển thị hàng chờ khám.
 *
 * KHÔNG dùng JWT (màn hình không đăng nhập) nhưng vẫn được bảo vệ 3 lớp:
 * 1. Display key: request phải mang mã bí mật cấu hình trong app.display.key
 *    (header "X-Display-Key", hoặc tham số ?key=). Sai mã -> 401,
 *    chưa cấu hình mã -> endpoint tắt hoàn toàn (404).
 * 2. Rate limit theo IP: chặn spam/DoS (mặc định 60 request/phút/IP).
 * 3. Giảm thiểu dữ liệu: chỉ trả số thứ tự, phòng, bác sĩ; tên bệnh nhân
 *    được che ở tầng service và có thể tắt hẳn qua app.display.show-patient-name.
 */
@RestController
@RequestMapping("/api/public/display")
public class PublicQueueDisplayController {

    /** Giới hạn request mỗi IP trong một cửa sổ thời gian */
    private static final int RATE_LIMIT_REQUESTS = 60;
    private static final long RATE_LIMIT_WINDOW_MS = 60_000;

    private final QueueService queueService;

    @Value("${app.display.key:}")
    private String displayKey;

    @Value("${app.display.show-patient-name:true}")
    private boolean showPatientName;

    /** Rate limiter đơn giản trong bộ nhớ: ip -> [windowStartEpochMs, count] */
    private final ConcurrentHashMap<String, long[]> rateLimiter = new ConcurrentHashMap<>();

    public PublicQueueDisplayController(QueueService queueService) {
        this.queueService = queueService;
    }

    @GetMapping("/queue")
    public ResponseEntity<?> getQueueBoard(
            @RequestHeader(value = "X-Display-Key", required = false) String headerKey,
            @RequestParam(value = "key", required = false) String paramKey,
            HttpServletRequest request) {

        // Lớp 2: rate limit theo IP (chặn spam trước cả khi đúng/sai mã)
        if (isRateLimited(resolveClientIp(request))) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new GenericResponse(false, "Quá nhiều yêu cầu, vui lòng thử lại sau"));
        }

        // Lớp 1a: chưa cấu hình mã -> tính năng tắt
        if (displayKey == null || displayKey.isBlank()) {
            return ResponseEntity.notFound().build();
        }

        // Lớp 1b: sai / thiếu mã -> từ chối
        String provided = (headerKey != null && !headerKey.isBlank()) ? headerKey : paramKey;
        if (!keyMatches(provided)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new GenericResponse(false, "Mã màn hình không hợp lệ"));
        }

        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .header("Expires", "0")
                .body(queueService.getPublicDisplayBoard(showPatientName));
    }

    /** So sánh mã theo thời gian hằng (constant-time) để chống timing attack */
    private boolean keyMatches(String provided) {
        if (provided == null) {
            return false;
        }
        return MessageDigest.isEqual(
                displayKey.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isRateLimited(String clientIp) {
        long now = System.currentTimeMillis();
        long[] slot = rateLimiter.compute(clientIp, (ip, prev) -> {
            if (prev == null || now - prev[0] >= RATE_LIMIT_WINDOW_MS) {
                return new long[]{now, 1L};
            }
            prev[1]++;
            return prev;
        });
        return slot[1] > RATE_LIMIT_REQUESTS;
    }

    /** Ưu tiên IP thật từ reverse proxy (nếu có), fallback về remoteAddr */
    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
