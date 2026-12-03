package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.example.demo.entity.Appointment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final SmsService smsService;
    private final EmailService emailService;

    @org.springframework.beans.factory.annotation.Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Autowired
    public NotificationService(SmsService smsService, EmailService emailService) {
        this.smsService = smsService;
        this.emailService = emailService;
    }

    /**
     * Notify when booking is successful: SMS + Email immediately.
     */
    public void notifyBookingSuccess(Appointment appointment, List<String> serviceNames) {
        log.info("========== NOTIFY BOOKING SUCCESS CALLED ==========");
        log.info("Appointment Code: " + appointment.getAppointmentCode());
        log.info("Email: " + appointment.getEmail());
        log.info("Phone: " + appointment.getPhone());
        
        String magicLink = frontendUrl + "/appointments/tracking?code=" + appointment.getAppointmentCode();
        
        // SMS - ALWAYS try to send if phone exists
        if (appointment.getPhone() != null && !appointment.getPhone().trim().isEmpty()) {
            try {
                String smsContent = "Dat lich thanh cong! Ma: " + appointment.getAppointmentCode() + 
                                  ". Xem chi tiet: " + magicLink;
                smsService.sendSms(appointment.getPhone(), smsContent);
                log.info("✓ SMS sent successfully to: " + appointment.getPhone());
            } catch (Exception e) {
                log.error("✗ ERROR sending SMS to " + appointment.getPhone() + ": " + e.getMessage());
                e.printStackTrace();
            }
        } else {
            log.info("⚠ No phone number - skipping SMS");
        }

        // Email
        if (appointment.getEmail() != null && !appointment.getEmail().trim().isEmpty()) {
            try {
                emailService.sendNewAppointmentNotification(
                    appointment.getEmail(),
                    appointment.getPatientName(),
                    appointment.getAppointmentCode(),
                    appointment.getAppointmentTime(),
                    appointment.getNotes(),
                    serviceNames,
                    magicLink
                );
                log.info("✓ Email sent successfully to: " + appointment.getEmail());
            } catch (Exception e) {
                log.error("✗ ERROR sending email to " + appointment.getEmail() + ": " + e.getMessage());
                e.printStackTrace();
            }
        } else {
            log.info("⚠ No email - skipping email");
        }
        
        log.info("===================================================");
    }

    /**
     * Notify when appointment changes: SMS immediately, Email after 30s.
     */
    public void notifyAppointmentChange(Appointment appointment, LocalDateTime oldTime, LocalDateTime newTime) {
        log.info("========== NOTIFY APPOINTMENT CHANGE CALLED ==========");
        log.info("Appointment Code: " + appointment.getAppointmentCode());
        log.info("Old Time: " + oldTime + " -> New Time: " + newTime);
        log.info("Phone: " + appointment.getPhone());
        log.info("Email: " + appointment.getEmail());
        
        String magicLink = frontendUrl + "/appointments/tracking?code=" + appointment.getAppointmentCode();

        // SMS Immediate - ALWAYS try to send if phone exists
        if (appointment.getPhone() != null && !appointment.getPhone().trim().isEmpty()) {
            try {
                String smsContent = "Lich kham thay doi! Ma: " + appointment.getAppointmentCode() + 
                                  ". Gio moi: " + newTime + ". Chi tiet: " + magicLink;
                smsService.sendSms(appointment.getPhone(), smsContent);
                log.info("✓ SMS sent successfully to: " + appointment.getPhone());
            } catch (Exception e) {
                log.error("✗ ERROR sending SMS to " + appointment.getPhone() + ": " + e.getMessage());
                e.printStackTrace();
            }
        } else {
            log.info("⚠ No phone number - skipping SMS");
        }

        // Email Delayed
        if (appointment.getEmail() != null && !appointment.getEmail().trim().isEmpty()) {
            log.info("Scheduling delayed email in 30 seconds...");
            sendDelayedEmail(appointment, oldTime, newTime, magicLink);
        } else {
            log.info("⚠ No email - skipping email");
        }
        
        log.info("======================================================");
    }

    /**
     * Notify when appointment status changes: SMS immediately, Email after 30s.
     */
    public void notifyStatusChange(Appointment appointment, String oldStatus, String newStatus) {
        log.info("========== NOTIFY STATUS CHANGE CALLED ==========");
        log.info("Appointment Code: " + appointment.getAppointmentCode());
        log.info("Old Status: " + oldStatus + " -> New Status: " + newStatus);
        log.info("Email: " + appointment.getEmail());
        log.info("Phone: " + appointment.getPhone());
        
        String magicLink = frontendUrl + "/appointments/tracking?code=" + appointment.getAppointmentCode();

        // SMS Immediate - ALWAYS try to send if phone exists
        if (appointment.getPhone() != null && !appointment.getPhone().trim().isEmpty()) {
            try {
                String smsContent = "Trang thai lich kham thay doi! Ma: " + appointment.getAppointmentCode() + 
                                  ". Trang thai moi: " + newStatus + ". Chi tiet: " + magicLink;
                smsService.sendSms(appointment.getPhone(), smsContent);
                log.info("✓ SMS sent successfully to: " + appointment.getPhone());
            } catch (Exception e) {
                log.error("✗ ERROR sending SMS to " + appointment.getPhone() + ": " + e.getMessage());
                e.printStackTrace();
            }
        } else {
            log.info("⚠ No phone number - skipping SMS");
        }

        // Email Delayed
        if (appointment.getEmail() != null && !appointment.getEmail().trim().isEmpty()) {
            log.info("Scheduling delayed email in 30 seconds...");
            sendDelayedStatusEmail(appointment, newStatus, magicLink);
        } else {
            log.info("⚠ No email - skipping email");
        }
        
        log.info("=================================================");
    }

    @Async
    public void sendDelayedEmail(Appointment appointment, LocalDateTime oldTime, LocalDateTime newTime, String magicLink) {
        try {
            Thread.sleep(30000); // Wait 30 seconds
            emailService.sendAppointmentUpdateNotification(
                appointment.getEmail(),
                appointment.getPatientName(),
                appointment.getAppointmentCode(),
                oldTime,
                newTime,
                magicLink
            );
            log.info("✓ Delayed email sent successfully to: " + appointment.getEmail());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Delayed email interrupted: " + e.getMessage());
        } catch (Exception e) {
            log.error("✗ ERROR sending delayed email: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Async
    public void sendDelayedStatusEmail(Appointment appointment, String newStatus, String magicLink) {
        try {
            Thread.sleep(30000); // Wait 30 seconds
            
            if ("Cancelled".equalsIgnoreCase(newStatus)) {
                emailService.sendAppointmentCancellationNotification(
                    appointment.getEmail(),
                    appointment.getPatientName(),
                    appointment.getAppointmentCode(),
                    magicLink
                );
            } else if ("Confirmed".equalsIgnoreCase(newStatus)) {
                emailService.sendAppointmentStatusChangeNotification(
                    appointment.getEmail(),
                    appointment.getPatientName(),
                    appointment.getAppointmentCode(),
                    newStatus,
                    magicLink
                );
            } else {
                emailService.sendAppointmentStatusChangeNotification(
                    appointment.getEmail(),
                    appointment.getPatientName(),
                    appointment.getAppointmentCode(),
                    newStatus,
                    magicLink
                );
            }
            log.info("✓ Delayed status email sent successfully to: " + appointment.getEmail());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Delayed email interrupted: " + e.getMessage());
        } catch (Exception e) {
            log.error("✗ ERROR sending delayed status email: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Send booking email notification only
     */
    public void sendBookingEmail(Appointment appointment, List<String> serviceNames) {
        log.info("========== SENDING BOOKING EMAIL ==========");
        log.info("Appointment Code: " + appointment.getAppointmentCode());
        log.info("Email: " + appointment.getEmail());
        
        if (appointment.getEmail() == null || appointment.getEmail().trim().isEmpty()) {
            log.info("⚠ Email is empty - SKIPPING");
            log.info("===========================================");
            return;
        }
        
        String magicLink = frontendUrl + "/appointments/tracking?code=" + appointment.getAppointmentCode();
        
        try {
            emailService.sendNewAppointmentNotification(
                appointment.getEmail(),
                appointment.getPatientName(),
                appointment.getAppointmentCode(),
                appointment.getAppointmentTime(),
                appointment.getNotes(),
                serviceNames,
                magicLink
            );
            log.info("✓ Email sent successfully!");
        } catch (Exception e) {
            log.error("✗ ERROR sending email: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Failed to send booking email", e);
        }
        log.info("===========================================");
    }
    
    /**
     * Send booking SMS notification only
     */
    public void sendBookingSms(Appointment appointment, List<String> serviceNames) {
        log.info("========== SENDING BOOKING SMS ==========");
        log.info("Appointment Code: " + appointment.getAppointmentCode());
        log.info("Phone: " + appointment.getPhone());
        
        if (appointment.getPhone() == null || appointment.getPhone().trim().isEmpty()) {
            log.info("⚠ Phone is empty - SKIPPING");
            log.info("=========================================");
            return;
        }
        
        String magicLink = frontendUrl + "/appointments/tracking?code=" + appointment.getAppointmentCode();
        
        // Build service names string for SMS
        String servicesText = "";
        if (serviceNames != null && !serviceNames.isEmpty()) {
            servicesText = " Dich vu: " + String.join(", ", serviceNames) + ".";
        }
        
        String smsContent = "Dat lich thanh cong! Ma: " + appointment.getAppointmentCode() + 
                          "." + servicesText + " Xem chi tiet: " + magicLink;
        
        try {
            String result = smsService.sendSms(appointment.getPhone(), smsContent);
            log.info("✓ SMS sent successfully! SID: " + result);
        } catch (Exception e) {
            log.error("✗ ERROR sending SMS: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Failed to send booking SMS to " + appointment.getPhone(), e);
        }
        log.info("=========================================");
    }
}