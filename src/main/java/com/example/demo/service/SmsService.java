package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import com.example.demo.config.TwilioConfig;
import org.springframework.stereotype.Service;

@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);

    private final TwilioConfig twilioConfig;

    public SmsService(TwilioConfig twilioConfig) {
        this.twilioConfig = twilioConfig;
    }

    public String sendSms(String phoneNumber, String message) {
        log.info("================= SMS SERVICE CALLED =================");
        log.info("Target Phone: " + phoneNumber);
        log.info("Message: " + message);
        log.info("Twilio Enabled: " + twilioConfig.isEnabled());
        
        // Check if Twilio is disabled - MOCK mode
        if (!twilioConfig.isEnabled()) {
            log.info("⚠ TWILIO IS DISABLED - RUNNING IN MOCK MODE");
            log.info("========== SMS MOCK (disabled) ==========");
            log.info("To: " + phoneNumber);
            log.info("Message: " + message);
            log.info("=========================================");
            return "MOCK_SMS_" + System.currentTimeMillis();
        }

        // Validate phone number format
        String validatedPhone = validatePhoneNumber(phoneNumber);
        if (validatedPhone == null) {
            String errorMsg = "Invalid phone number format: " + phoneNumber + 
                            ". Expected format: 0824106982 or +84824106982";
            log.error("✗ VALIDATION FAILED: " + errorMsg);
            throw new IllegalArgumentException(errorMsg);
        }

        log.info("✓ Phone validated: " + phoneNumber + " -> " + validatedPhone);
        log.info("Using Twilio From Number: " + twilioConfig.getFromNumber());

        try {
            // Send via Twilio
            Message twilioMsg = Message.creator(
                    new PhoneNumber(validatedPhone),                    // Recipient
                    new PhoneNumber(twilioConfig.getFromNumber()),      // From (Twilio number)
                    message                                              // Message content
            ).create();

            log.info("✓✓✓ SMS SENT SUCCESSFULLY VIA TWILIO ✓✓✓");
            log.info("Twilio SID: " + twilioMsg.getSid());
            log.info("Status: " + twilioMsg.getStatus());
            log.info("To: " + twilioMsg.getTo());
            log.info("From: " + twilioMsg.getFrom());
            log.info("======================================================");
            
            return twilioMsg.getSid();
            
        } catch (com.twilio.exception.ApiException e) {
            // Twilio API specific errors
            log.error("✗✗✗ TWILIO API ERROR ✗✗✗");
            log.error("Error Code: " + e.getCode());
            log.error("Error Message: " + e.getMessage());
            log.error("More Info: " + e.getMoreInfo());
            log.error("Status Code: " + e.getStatusCode());
            e.printStackTrace();
            
            throw new RuntimeException("Twilio API Error [" + e.getCode() + "]: " + e.getMessage(), e);
            
        } catch (Exception e) {
            // General errors
            log.error("✗✗✗ UNEXPECTED ERROR SENDING SMS ✗✗✗");
            log.error("Error Type: " + e.getClass().getName());
            log.error("Error Message: " + e.getMessage());
            e.printStackTrace();
            log.error("======================================================");
            
            throw new RuntimeException("Failed to send SMS to " + phoneNumber + ": " + e.getMessage(), e);
        }
    }

    /**
     * Validate and format phone number to E.164 format
     * Supports multiple Vietnamese formats:
     * - 0824106982 -> +84824106982
     * - +84824106982 -> +84824106982
     * - 84824106982 -> +84824106982
     */
    private String validatePhoneNumber(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            log.info("⚠ Phone is null or empty");
            return null;
        }

        // Remove spaces and special characters (except +)
        String cleaned = phone.replaceAll("[\\s()-]", "");
        log.info("Phone after cleaning: " + cleaned);

        // Convert to E.164 format for Vietnam (+84)
        if (cleaned.startsWith("0")) {
            // Vietnamese number: 0824106982 -> +84824106982
            String converted = "+84" + cleaned.substring(1);
            log.info("Converted format (0xxx -> +84xxx): " + converted);
            return converted;
            
        } else if (cleaned.startsWith("+84")) {
            // Already in E.164 format
            log.info("Already in E.164 format: " + cleaned);
            return cleaned;
            
        } else if (cleaned.startsWith("84")) {
            // Missing + sign: 84824106982 -> +84824106982
            String converted = "+" + cleaned;
            log.info("Added + prefix: " + converted);
            return converted;
        }

        // Invalid format
        log.info("⚠ Invalid phone format: " + cleaned);
        return null;
    }

    /**
     * Check if phone number is valid Vietnamese format
     */
    public boolean isValidVietnamesePhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return false;
        }

        String cleaned = phone.replaceAll("[\\s()-]", "");
        
        // Check if it matches Vietnamese phone patterns
        return cleaned.startsWith("0") ||           // 0824106982
               cleaned.startsWith("+84") ||         // +84824106982
               cleaned.startsWith("84");            // 84824106982
    }
}