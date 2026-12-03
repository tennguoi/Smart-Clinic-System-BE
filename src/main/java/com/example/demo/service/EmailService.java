package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EnableAsync
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private EmailTemplateService emailTemplateService;

    @Autowired
    private ClinicService clinicService;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${app.base-url:http://localhost:8082}")
    private String baseUrl;

    private String getLogoUrl() {
        try {
            var clinic = clinicService.getClinicEntity();
            if (clinic != null && clinic.getLogoUrl() != null && !clinic.getLogoUrl().isEmpty()) {
                // Logo URL từ clinic đã ở dạng tương đối, cần thêm baseUrl
                return baseUrl + clinic.getLogoUrl();
            }
        } catch (Exception e) {
            log.error("⚠️ Could not fetch clinic logo: " + e.getMessage());
        }
        // Fallback to default logo
        return baseUrl + "/images/logo.png";
    }

    private void sendHtmlEmail(String to, String subject, String htmlContent) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(htmlContent, true); // true = HTML

        mailSender.send(message);
    }

    @Async
    public void sendOtpEmail(String toEmail, String patientName, String otp) {
        try {
            var template = emailTemplateService.getTemplateByType("OTP");

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("otp", otp);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ OTP EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendAppointmentConfirmation(String toEmail, String patientName, String appointmentCode,
            String appointmentTime, String confirmedByName) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_CONFIRMATION");

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("appointmentTime", appointmentTime);
            placeholders.put("confirmedByName", confirmedByName);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT CONFIRMATION EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendAppointmentPendingNotification(String toEmail, String patientName, String appointmentCode,
            LocalDateTime appointmentTime, String phone, String notes, String serviceNames) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_PENDING");

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            String formattedTime = appointmentTime != null ? appointmentTime.format(formatter) : "Chưa xác định";
            String services = (serviceNames != null && !serviceNames.isEmpty()) ? serviceNames : "Không có dịch vụ nào";
            String userNotes = (notes != null && !notes.isEmpty()) ? notes : "Không có";

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("appointmentTime", formattedTime);
            placeholders.put("phone", phone);
            placeholders.put("serviceNames", services);
            placeholders.put("notes", userNotes);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT PENDING EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendAppointmentReminder(String toEmail, String patientName, String appointmentCode,
            LocalDateTime appointmentTime) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_REMINDER");

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            String formattedTime = appointmentTime != null ? appointmentTime.format(formatter) : "Chưa xác định";

            LocalDateTime now = LocalDateTime.now();
            long hoursUntilAppointment = java.time.Duration.between(now, appointmentTime).toHours();

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("appointmentTime", formattedTime);
            placeholders.put("hoursUntilAppointment", String.valueOf(hoursUntilAppointment));
            placeholders.put("clinicEmail", fromEmail);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT REMINDER EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendNewAppointmentNotification(String toEmail, String patientName, String appointmentCode,
            LocalDateTime appointmentTime, String notes, List<String> serviceNames, String magicLink) {
        try {
            log.info("========== SENDING HTML EMAIL VIA SMTP ==========");
            log.info("To: " + toEmail);

            var template = emailTemplateService.getTemplateByType("NEW_APPOINTMENT");

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            String formattedTime = appointmentTime != null ? appointmentTime.format(formatter) : "Chưa xác định";
            String services = (serviceNames != null && !serviceNames.isEmpty()) ? String.join(", ", serviceNames)
                    : "Không có dịch vụ nào";
            String note = (notes != null && !notes.trim().isEmpty()) ? notes : "Không có";

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("appointmentTime", formattedTime);
            placeholders.put("serviceNames", services);
            placeholders.put("notes", note);
            placeholders.put("magicLink", magicLink);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            log.info("About to send HTML email via mailSender...");
            sendHtmlEmail(toEmail, subject, content);
            log.info("✓ HTML Email sent successfully to: " + toEmail);
            log.info("================================================");

        } catch (Exception e) {
            log.error("❌ NEW APPOINTMENT EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException(e);
        }
    }

    @Async
    public void sendAppointmentUpdateNotification(String toEmail, String patientName, String appointmentCode,
            LocalDateTime oldTime, LocalDateTime newTime, String magicLink) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_UPDATE");

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            String formattedOldTime = oldTime != null ? oldTime.format(formatter) : "Chưa xác định";
            String formattedNewTime = newTime != null ? newTime.format(formatter) : "Chưa xác định";

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("oldTime", formattedOldTime);
            placeholders.put("newTime", formattedNewTime);
            placeholders.put("magicLink", magicLink);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT UPDATE EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendAppointmentCancellationNotification(String toEmail, String patientName, String appointmentCode,
            String magicLink) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_CANCELLATION");

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("magicLink", magicLink);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT CANCELLATION EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendAppointmentStatusChangeNotification(String toEmail, String patientName, String appointmentCode,
            String newStatus, String magicLink) {
        try {
            var template = emailTemplateService.getTemplateByType("APPOINTMENT_STATUS_CHANGE");

            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("patientName", patientName);
            placeholders.put("appointmentCode", appointmentCode);
            placeholders.put("newStatus", newStatus);
            placeholders.put("magicLink", magicLink);
            placeholders.put("logoUrl", getLogoUrl());

            String subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
            String content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);

            sendHtmlEmail(toEmail, subject, content);
        } catch (Exception e) {
            log.error("❌ APPOINTMENT STATUS CHANGE EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Email nhắc hẹn tái khám (Task 3.6) — ưu tiên template FOLLOW_UP_REMINDER,
     * không có template thì dùng mẫu HTML mặc định.
     */
    @Async
    public void sendFollowUpReminder(String toEmail, String patientName, java.time.LocalDate followUpDate,
            String reason, String doctorName) {
        try {
            String formattedDate = followUpDate != null
                    ? followUpDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    : "Chưa xác định";
            String logoUrl = getLogoUrl();

            String subject;
            String content;
            try {
                var template = emailTemplateService.getTemplateByType("FOLLOW_UP_REMINDER");
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("patientName", patientName);
                placeholders.put("followUpDate", formattedDate);
                placeholders.put("reason", reason != null && !reason.isBlank() ? reason : "Không có");
                placeholders.put("doctorName", doctorName != null ? doctorName : "Bác sĩ điều trị");
                placeholders.put("logoUrl", logoUrl);
                subject = emailTemplateService.replacePlaceholders(template.getSubject(), placeholders);
                content = emailTemplateService.replacePlaceholders(template.getContent(), placeholders);
            } catch (Exception templateError) {
                // Fallback: mẫu HTML mặc định
                subject = "Nhắc lịch tái khám — " + formattedDate;
                String safeReason = reason != null && !reason.isBlank() ? reason : "Không có dặn dò đặc biệt";
                String safeDoctor = doctorName != null ? doctorName : "Bác sĩ điều trị";
                content = """
                        <div style="font-family:Arial,sans-serif;max-width:600px;margin:0 auto;">
                          <img src="%s" alt="logo" style="height:56px;"/>
                          <h2 style="color:#0ABAB5;">Nhắc lịch tái khám</h2>
                          <p>Xin chào <b>%s</b>,</p>
                          <p>Phòng kính mời bạn quay lại tái khám vào ngày <b style="color:#0ABAB5;">%s</b>.</p>
                          <p><b>Dặn dò của bác sĩ:</b> %s</p>
                          <p><b>Bác sĩ hẹn:</b> %s</p>
                          <p style="color:#888;">Vui lòng đến đúng giờ. Nếu cần đổi lịch, vui lòng liên hệ phòng khám.</p>
                        </div>
                        """.formatted(logoUrl, patientName, formattedDate, safeReason, safeDoctor);
            }

            sendHtmlEmail(toEmail, subject, content);
            log.info("✅ Đã gửi email nhắc tái khám tới {}", toEmail);
        } catch (Exception e) {
            log.error("❌ FOLLOW-UP REMINDER EMAIL ERROR: " + e.getMessage());
            e.printStackTrace();
        }
    }
}