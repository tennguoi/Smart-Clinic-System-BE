package com.example.demo.controller.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.example.demo.dto.appointment.AppointmentResponse;
import com.example.demo.entity.Appointment;
import com.example.demo.repository.AppointmentRepository;
import com.example.demo.service.AppointmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public/appointments")
public class PublicAppointmentController {

    private static final Logger log = LoggerFactory.getLogger(PublicAppointmentController.class);
    private final AppointmentService service;
    private final AppointmentRepository repository;

    public PublicAppointmentController(AppointmentService service, AppointmentRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping("/quick-book")
    public ResponseEntity<AppointmentResponse> quickBook(
            @Valid @RequestBody com.example.demo.dto.appointment.AppointmentRequest req) {
        log.info("==================== PUBLIC QUICK-BOOK REQUEST ====================");
        log.info("Patient Name: " + req.patientName());
        log.info("Phone: " + req.phone());
        log.info("Email: " + req.email());
        log.info("Appointment Time: " + req.appointmentTime());
        log.info("Service IDs: " + req.serviceIds());
        log.info("===================================================================");

        // Không bọc try/catch để SlotAlreadyBookedException (409) và lỗi validate (400)
        // được GlobalExceptionHandler xử lý đúng chuẩn.
        AppointmentResponse response = service.quickBook(req);

        log.info("==================== QUICK-BOOK RESPONSE ====================");
        log.info("Created Appointment Code: " + response.appointmentCode());
        log.info("=============================================================");

        return ResponseEntity.ok(response);
    }

    @GetMapping("/track/{code}")
    public ResponseEntity<AppointmentResponse> trackByCode(@PathVariable String code) {
        log.info("==================== TRACKING REQUEST ====================");
        log.info("Tracking Code: " + code);
        log.info("==========================================================");
        
        Appointment appointment = repository.findByAppointmentCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lịch hẹn với mã: " + code));
        
        AppointmentResponse response = service.toResponse(appointment);
        return ResponseEntity.ok(response);
    }
}
