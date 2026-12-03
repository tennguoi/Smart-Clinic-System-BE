package com.example.demo.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import com.example.demo.dto.MedicalRecordSearchCriteria;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import com.example.demo.dto.*;
import com.example.demo.dto.prescription.AddPrescriptionRequest;
import com.example.demo.dto.prescription.PrescriptionResponse;
import com.example.demo.entity.*;
import com.example.demo.entity.MedicalRecordServiceEntity;
import com.example.demo.entity.Patient;
import com.example.demo.repository.*;
import com.example.demo.repository.PatientRepository;
import com.example.demo.util.JwtUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MedicalRecordService {

    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final JwtUtil jwtUtil;
    private final QueueRepository queueRepository;
    private final ServiceRepository serviceRepository;
    private final MedicalRecordServiceRepository medicalRecordServiceRepository;
    private final com.example.demo.repository.Icd10Repository icd10Repository;
    private final com.example.demo.repository.PrescriptionItemRepository prescriptionItemRepository;
    private final com.example.demo.repository.MedicineRepository medicineRepository;
    private final BillingService billingService;
    private final FollowUpService followUpService;

    public MedicalRecordService(MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            UserRepository userRepository,
            PatientRepository patientRepository,
            JwtUtil jwtUtil,
            QueueRepository queueRepository,
            ServiceRepository serviceRepository,
            MedicalRecordServiceRepository medicalRecordServiceRepository,
            com.example.demo.repository.Icd10Repository icd10Repository,
            com.example.demo.repository.PrescriptionItemRepository prescriptionItemRepository,
            com.example.demo.repository.MedicineRepository medicineRepository,
            BillingService billingService,
            FollowUpService followUpService) {
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.jwtUtil = jwtUtil;
        this.queueRepository = queueRepository;
        this.serviceRepository = serviceRepository;
        this.medicalRecordServiceRepository = medicalRecordServiceRepository;
        this.icd10Repository = icd10Repository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.medicineRepository = medicineRepository;
        this.billingService = billingService;
        this.followUpService = followUpService;
    }

    @Transactional
    public MedicalRecordResponse create(String bearerToken, MedicalRecordRequest request) {
        String token = extractToken(bearerToken);
        UUID doctorId = jwtUtil.getUserIdFromToken(token);
        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new RuntimeException("Doctor not found"));

        Patient patient = null;
        String patientName = null;

        // Ưu tiên lấy từ patientId nếu có
        if (request.getPatientId() != null) {
            patient = patientRepository.findById(request.getPatientId())
                    .orElseThrow(
                            () -> new RuntimeException("Không tìm thấy bệnh nhân với ID: " + request.getPatientId()));
            patientName = patient.getFullName();
        } else if (request.getPatientName() != null && !request.getPatientName().trim().isEmpty()) {
            patientName = request.getPatientName().trim();
        }

        validateIcd10(request.getIcd10Code());

        MedicalRecord record = MedicalRecord.builder()
                .doctor(doctor)
                .patient(patient) // Gán patient nếu có
                .patientName(patientName)
                .diagnosis(request.getDiagnosis())
                .treatmentNotes(request.getTreatmentNotes())
                .chiefComplaint(request.getChiefComplaint())
                .history(request.getHistory())
                .physicalExam(request.getPhysicalExam())
                .icd10Code(resolveIcd10Code(request.getIcd10Code()))
                .icd10Name(resolveIcd10Name(request.getIcd10Code(), request.getIcd10Name()))
                .conclusion(request.getConclusion())
                .followUpDate(request.getFollowUpDate())
                .temperature(request.getTemperature())
                .bpSystolic(request.getBpSystolic())
                .bpDiastolic(request.getBpDiastolic())
                .heartRate(request.getHeartRate())
                .respiratoryRate(request.getRespiratoryRate())
                .weight(request.getWeight())
                .height(request.getHeight())
                .spo2(request.getSpo2())
                .build();

        record = medicalRecordRepository.save(record);
        return toResponse(record);
    }

    @Transactional
    public void addPrescriptionToRecord(AddPrescriptionRequest request) {
        if (request.getRecordId() == null) {
            throw new IllegalArgumentException("recordId không được để trống");
        }
        if (request.getDrugs() == null || request.getDrugs().trim().isEmpty()) {
            throw new IllegalArgumentException("Tên thuốc (drugs) không được để trống");
        }
        if (request.getInstructions() == null || request.getInstructions().trim().isEmpty()) {
            throw new IllegalArgumentException("Hướng dẫn sử dụng (instructions) không được để trống");
        }

        MedicalRecord record = medicalRecordRepository.findById(request.getRecordId())
                .orElseThrow(
                        () -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + request.getRecordId()));
        assertEditable(record);

        Optional<Prescription> existingPrescriptionOpt = prescriptionRepository.findByRecordId(request.getRecordId());

        if (existingPrescriptionOpt.isPresent()) {
            Prescription prescription = existingPrescriptionOpt.get();
            String existingDrugs = prescription.getDrugs();
            String newDrugs = request.getDrugs().trim();
            String updatedDrugs = existingDrugs + "\n" + newDrugs;

            String existingInstructions = prescription.getInstructions();
            String newInstructions = request.getInstructions().trim();
            String updatedInstructions = existingInstructions + "\n" + newInstructions;

            prescription.setDrugs(updatedDrugs);
            prescription.setInstructions(updatedInstructions);
            prescriptionRepository.save(prescription);
        } else {
            Prescription prescription = Prescription.builder()
                    .medicalRecord(record)
                    .drugs(request.getDrugs().trim())
                    .instructions(request.getInstructions().trim())
                    .build();
            prescriptionRepository.save(prescription);
        }
    }

    /**
     * Lưu đơn thuốc có cấu trúc (Task 2.7): thay toàn bộ danh sách thuốc của đơn.
     */
    @Transactional
    public PrescriptionResponse saveStructuredPrescription(com.example.demo.dto.prescription.StructuredPrescriptionRequest request) {
        MedicalRecord record = medicalRecordRepository.findById(request.getRecordId())
                .orElseThrow(() -> new RuntimeException(
                        "Không tìm thấy hồ sơ bệnh án với ID: " + request.getRecordId()));
        assertEditable(record);

        Prescription prescription = prescriptionRepository.findByRecordId(request.getRecordId())
                .orElseGet(() -> prescriptionRepository.save(Prescription.builder()
                        .medicalRecord(record)
                        .drugs("")
                        .instructions(request.getInstructions() != null ? request.getInstructions() : "")
                        .build()));

        if (request.getInstructions() != null) {
            prescription.setInstructions(request.getInstructions());
        }

        // Xóa các dòng cũ rồi thêm mới
        prescription.getItems().clear();
        prescriptionRepository.save(prescription);

        for (com.example.demo.dto.prescription.PrescriptionItemRequest itemReq : request.getItems()) {
            Medicine medicine = itemReq.getMedicineId() != null
                    ? medicineRepository.findById(itemReq.getMedicineId()).orElse(null)
                    : null;

            int quantity = itemReq.getQuantity() != null ? itemReq.getQuantity() : 0;
            if (quantity <= 0) {
                int perDay = nz(itemReq.getMorningDose()) + nz(itemReq.getNoonDose())
                        + nz(itemReq.getAfternoonDose()) + nz(itemReq.getEveningDose());
                int days = itemReq.getDurationDays() != null ? itemReq.getDurationDays() : 1;
                quantity = Math.max(perDay * days, 1);
            }

            PrescriptionItem item = PrescriptionItem.builder()
                    .prescription(prescription)
                    .medicine(medicine)
                    .medicineName(itemReq.getMedicineName() != null ? itemReq.getMedicineName().trim() : "Không rõ")
                    .unit(itemReq.getUnit() != null ? itemReq.getUnit()
                            : (medicine != null ? medicine.getUnit() : null))
                    .dosage(itemReq.getDosage())
                    .frequency(itemReq.getFrequency())
                    .route(itemReq.getRoute())
                    .morningDose(itemReq.getMorningDose())
                    .noonDose(itemReq.getNoonDose())
                    .afternoonDose(itemReq.getAfternoonDose())
                    .eveningDose(itemReq.getEveningDose())
                    .durationDays(itemReq.getDurationDays())
                    .quantity(quantity)
                    .beforeAfterMeal(itemReq.getBeforeAfterMeal())
                    .notes(itemReq.getNotes())
                    .build();
            prescription.getItems().add(item);
        }
        prescriptionRepository.save(prescription);

        return toPrescriptionResponse(prescription, record.getRecordId());
    }

    private int nz(Integer value) {
        return value != null ? value : 0;
    }

    private PrescriptionResponse toPrescriptionResponse(Prescription prescription, UUID recordId) {
        List<com.example.demo.dto.prescription.PrescriptionItemResponse> items = prescriptionItemRepository
                .findByPrescription_PrescriptionId(prescription.getPrescriptionId()).stream()
                .map(pi -> com.example.demo.dto.prescription.PrescriptionItemResponse.builder()
                        .itemId(pi.getItemId())
                        .medicineId(pi.getMedicine() != null ? pi.getMedicine().getMedicineId() : null)
                        .medicineName(pi.getMedicineName())
                        .unit(pi.getUnit())
                        .dosage(pi.getDosage())
                        .frequency(pi.getFrequency())
                        .route(pi.getRoute())
                        .morningDose(pi.getMorningDose())
                        .noonDose(pi.getNoonDose())
                        .afternoonDose(pi.getAfternoonDose())
                        .eveningDose(pi.getEveningDose())
                        .durationDays(pi.getDurationDays())
                        .quantity(pi.getQuantity())
                        .beforeAfterMeal(pi.getBeforeAfterMeal())
                        .notes(pi.getNotes())
                        .build())
                .toList();

        return PrescriptionResponse.builder()
                .prescriptionId(prescription.getPrescriptionId())
                .recordId(recordId)
                .drugs(prescription.getDrugs())
                .instructions(prescription.getInstructions())
                .issuedAt(prescription.getIssuedAt())
                .items(items)
                .build();
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> listByPatient(UUID patientId) {
        return medicalRecordRepository.findByPatient_PatientIdOrderByCreatedAtDesc(patientId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> listMyCreated(String bearerToken) {
        String token = extractToken(bearerToken);
        UUID doctorId = jwtUtil.getUserIdFromToken(token);
        return medicalRecordRepository.findByDoctor_UserIdOrderByCreatedAtDesc(doctorId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> listAll() {
        return medicalRecordRepository.findAll()
                .stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> searchMyRecords(MedicalRecordSearchCriteria criteria) {
        Specification<MedicalRecord> spec = buildSearchSpec(criteria);
        return medicalRecordRepository.findAll(spec)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PatientHistorySummaryResponse> getPatientHistorySummary(MedicalRecordSearchCriteria criteria) {
        Specification<MedicalRecord> spec = buildSearchSpec(criteria);
        // Lấy tất cả hồ sơ thỏa mãn điều kiện
        List<MedicalRecord> records = medicalRecordRepository.findAll(spec);

        // Group by PatientID
        // Với bệnh nhân vãng lai (PatientID == null), ta group theo RecordID (mỗi bản
        // ghi 1 dòng)
        java.util.Map<Object, List<MedicalRecord>> grouped = new java.util.HashMap<>();

        for (MedicalRecord r : records) {
            if (r.getPatient() != null) {
                grouped.computeIfAbsent(r.getPatient().getPatientId(), k -> new ArrayList<>()).add(r);
            } else {
                grouped.computeIfAbsent(r.getRecordId(), k -> new ArrayList<>()).add(r);
            }
        }

        List<PatientHistorySummaryResponse> result = new ArrayList<>();

        for (List<MedicalRecord> list : grouped.values()) {
            if (list.isEmpty())
                continue;

            // Tìm lần khám gần nhất
            MedicalRecord latest = list.stream()
                    .max(java.util.Comparator.comparing(MedicalRecord::getCreatedAt))
                    .orElse(list.get(0));

            Patient p = latest.getPatient();

            result.add(PatientHistorySummaryResponse.builder()
                    .patientId(p != null ? p.getPatientId() : null)
                    .patientName(latest.getPatientName()) // Ưu tiên tên trong record nếu patient null, hoặc hiển thị
                                                          // tên tại thời điểm khám
                    .phone(p != null ? p.getPhone() : null)
                    .idNumber(p != null ? p.getIdNumber() : null)
                    .insuranceNumber(p != null ? p.getInsuranceNumber() : null)
                    .email(p != null ? p.getEmail() : null)
                    .visitCount(list.size())
                    .lastVisitDate(latest.getCreatedAt())
                    .build());
        }

        // Sắp xếp theo ngày khám gần nhất giảm dần
        result.sort((a, b) -> b.getLastVisitDate().compareTo(a.getLastVisitDate()));

        return result;
    }

    private Specification<MedicalRecord> buildSearchSpec(MedicalRecordSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Chỉ lấy hồ sơ của Bác sĩ đang request
            if (criteria.getDoctorId() != null) {
                // "doctor" vẫn là User, nên trỏ vào userId
                predicates.add(cb.equal(root.get("doctor").get("userId"), criteria.getDoctorId()));
            }

            // 2. TÌM KIẾM THÔNG MINH (Bao gồm cả Vãng lai & Patient hệ thống)
            // Tìm theo: Tên, SĐT, CCCD, Bảo hiểm y tế, Chẩn đoán
            if (criteria.getKeyword() != null && !criteria.getKeyword().trim().isEmpty()) {
                String key = criteria.getKeyword().trim().toLowerCase();

                // ✅ SỬA LẠI: Dùng pattern đơn giản nhất bao bọc bởi 2 dấu %
                // Ví dụ: Nhập "du" sẽ thành "%du%", tìm được "Dung", "Dieu", "Minh Du"...
                String pattern = "%" + key + "%";

                // --- KẾT NỐI VỚI BẢNG PATIENT (Dùng LEFT JOIN) ---
                Join<MedicalRecord, Patient> patientJoin = root.join("patient", JoinType.LEFT);

                // A. TÌM KHÁCH VÃNG LAI (Tìm trong cột patientName của MedicalRecord)
                // coalesce để tránh lỗi null, lower để không phân biệt hoa thường
                var tempName = cb.lower(cb.coalesce(root.get("patientName"), ""));
                Predicate matchTempName = cb.like(tempName, pattern);

                // B. TÌM KHÁCH HỆ THỐNG - TÊN (Tìm trong bảng Patient)
                var realName = cb.lower(cb.coalesce(patientJoin.get("fullName"), ""));
                Predicate matchRealName = cb.like(realName, pattern);

                // C. TÌM KHÁCH HỆ THỐNG - SĐT (Tìm trong bảng Patient)
                var phone = cb.coalesce(patientJoin.get("phone"), "");
                Predicate matchPhone = cb.like(phone, pattern);

                // D. TÌM THEO CCCD/CMND (Tìm trong bảng Patient)
                var idNumber = cb.coalesce(patientJoin.get("idNumber"), "");
                Predicate matchIdNumber = cb.like(idNumber, pattern);

                // E. TÌM THEO SỐ BẢO HIỂM Y TẾ (Tìm trong bảng Patient)
                var insuranceNumber = cb.coalesce(patientJoin.get("insuranceNumber"), "");
                Predicate matchInsurance = cb.like(insuranceNumber, pattern);

                // F. TÌM THEO CHẨN ĐOÁN (Tìm trong MedicalRecord)
                var diagnosis = cb.lower(cb.coalesce(root.get("diagnosis"), ""));
                Predicate matchDiagnosis = cb.like(diagnosis, pattern);

                // ===> GỘP TẤT CẢ LẠI BẰNG OR <===
                predicates.add(
                        cb.or(matchTempName, matchRealName, matchPhone, matchIdNumber, matchInsurance, matchDiagnosis));
            }

            // 3. Tìm theo ngày tháng
            if (criteria.getStartDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), criteria.getStartDate().atStartOfDay()));
            }
            if (criteria.getEndDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), criteria.getEndDate().atTime(23, 59, 59)));
            }

            query.orderBy(cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional
    public MedicalRecordDetailResponse updateRecord(UUID recordId, UpdateMedicalRecordRequest request) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + recordId));

        assertEditable(record);
        validateIcd10(request.getIcd10Code());

        if (request.getPatientId() != null) {
            Patient patient = patientRepository.findById(request.getPatientId())
                    .orElseThrow(
                            () -> new RuntimeException("Không tìm thấy bệnh nhân với ID: " + request.getPatientId()));
            record.setPatient(patient);
            record.setPatientName(patient.getFullName());
        } else if (request.getPatientName() != null && !request.getPatientName().trim().isEmpty()) {
            record.setPatientName(request.getPatientName().trim());
        }

        if (request.getDiagnosis() != null) {
            record.setDiagnosis(request.getDiagnosis());
        }
        if (request.getTreatmentNotes() != null) {
            record.setTreatmentNotes(request.getTreatmentNotes());
        }
        if (request.getChiefComplaint() != null) {
            record.setChiefComplaint(request.getChiefComplaint());
        }
        if (request.getHistory() != null) {
            record.setHistory(request.getHistory());
        }
        if (request.getPhysicalExam() != null) {
            record.setPhysicalExam(request.getPhysicalExam());
        }
        if (request.getIcd10Code() != null) {
            record.setIcd10Code(resolveIcd10Code(request.getIcd10Code()));
            record.setIcd10Name(resolveIcd10Name(request.getIcd10Code(), request.getIcd10Name()));
        }
        if (request.getConclusion() != null) {
            record.setConclusion(request.getConclusion());
        }
        if (request.getFollowUpDate() != null) {
            record.setFollowUpDate(request.getFollowUpDate());
        }
        if (request.getTemperature() != null) {
            record.setTemperature(request.getTemperature());
        }
        if (request.getBpSystolic() != null) {
            record.setBpSystolic(request.getBpSystolic());
        }
        if (request.getBpDiastolic() != null) {
            record.setBpDiastolic(request.getBpDiastolic());
        }
        if (request.getHeartRate() != null) {
            record.setHeartRate(request.getHeartRate());
        }
        if (request.getRespiratoryRate() != null) {
            record.setRespiratoryRate(request.getRespiratoryRate());
        }
        if (request.getWeight() != null) {
            record.setWeight(request.getWeight());
        }
        if (request.getHeight() != null) {
            record.setHeight(request.getHeight());
        }
        if (request.getSpo2() != null) {
            record.setSpo2(request.getSpo2());
        }
        record.computeBmi();
        record = medicalRecordRepository.save(record);

        if (request.getPrescription() != null) {
            UpdateMedicalRecordRequest.PrescriptionUpdateRequest prescriptionRequest = request.getPrescription();
            Optional<Prescription> existingPrescriptionOpt = prescriptionRepository.findByRecordId(recordId);

            if (existingPrescriptionOpt.isPresent()) {
                Prescription prescription = existingPrescriptionOpt.get();
                if (prescriptionRequest.getDrugs() != null) {
                    prescription.setDrugs(prescriptionRequest.getDrugs());
                }
                if (prescriptionRequest.getInstructions() != null) {
                    prescription.setInstructions(prescriptionRequest.getInstructions());
                }
                prescriptionRepository.save(prescription);
            } else {
                Prescription newPrescription = Prescription.builder()
                        .medicalRecord(record)
                        .drugs(prescriptionRequest.getDrugs() != null ? prescriptionRequest.getDrugs() : "")
                        .instructions(
                                prescriptionRequest.getInstructions() != null ? prescriptionRequest.getInstructions()
                                        : "")
                        .build();
                prescriptionRepository.save(newPrescription);
            }
        }
        return getRecordDetail(recordId);
    }

    @Transactional(readOnly = true)
    public MedicalRecordDetailResponse getRecordDetail(UUID recordId) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + recordId));

        PrescriptionResponse prescriptionResponse = null;
        Optional<Prescription> prescriptionOpt = prescriptionRepository.findByRecordId(recordId);
        if (prescriptionOpt.isPresent()) {
            Prescription prescription = prescriptionOpt.get();
            prescriptionResponse = toPrescriptionResponse(prescription, record.getRecordId());
        }

        String finalPatientName = record.getPatientName();
        if ((finalPatientName == null || finalPatientName.trim().isEmpty()) && record.getPatient() != null) {
            try {
                finalPatientName = record.getPatient().getFullName();
            } catch (Exception e) {
                finalPatientName = record.getPatientName();
            }
        }

        return MedicalRecordDetailResponse.builder()
                .recordId(record.getRecordId())
                .patientId(record.getPatient() != null ? record.getPatient().getPatientId() : null)
                .patientName(finalPatientName)
                .doctorId(record.getDoctor() != null ? record.getDoctor().getUserId() : null)
                .doctorName(record.getDoctor() != null ? record.getDoctor().getFullName() : null)
                .diagnosis(record.getDiagnosis())
                .treatmentNotes(record.getTreatmentNotes())
                .createdAt(record.getCreatedAt())
                .icd10Code(record.getIcd10Code())
                .icd10Name(record.getIcd10Name())
                .chiefComplaint(record.getChiefComplaint())
                .history(record.getHistory())
                .physicalExam(record.getPhysicalExam())
                .conclusion(record.getConclusion())
                .followUpDate(record.getFollowUpDate())
                .status(record.getStatus() != null ? record.getStatus().name() : null)
                .signedAt(record.getSignedAt())
                .signedByName(record.getSignedBy() != null ? record.getSignedBy().getFullName() : null)
                .signatureHash(record.getSignatureHash())
                .temperature(record.getTemperature())
                .bpSystolic(record.getBpSystolic())
                .bpDiastolic(record.getBpDiastolic())
                .heartRate(record.getHeartRate())
                .respiratoryRate(record.getRespiratoryRate())
                .weight(record.getWeight())
                .height(record.getHeight())
                .bmi(record.getBmi())
                .spo2(record.getSpo2())
                .prescription(prescriptionResponse)
                .services(
                        medicalRecordServiceRepository.findAllByMedicalRecord_RecordId(record.getRecordId())
                                .stream()
                                .map(ms -> new ExaminationSummaryResponse.ExaminationServiceItem(
                                        ms.getService().getServiceId(),
                                        ms.getService().getName(),
                                        ms.getService().getCategory() != null
                                                ? ms.getService().getCategory().getDisplayName()
                                                : null,
                                        ms.getQuantity(),
                                        ms.getUnitPrice(),
                                        ms.getUnitPrice().multiply(BigDecimal.valueOf(ms.getQuantity())),
                                        ms.getNote()))
                                .collect(Collectors.toList()))
                .build();
    }

    private MedicalRecordResponse toResponse(MedicalRecord r) {
        String finalPatientName = r.getPatientName();
        if ((finalPatientName == null || finalPatientName.trim().isEmpty()) && r.getPatient() != null) {
            try {
                finalPatientName = r.getPatient().getFullName();
            } catch (Exception e) {
                finalPatientName = r.getPatientName();
            }
        }
        return MedicalRecordResponse.builder()
                .recordId(r.getRecordId())
                .patientId(r.getPatient() != null ? r.getPatient().getPatientId() : null)
                .patientName(finalPatientName)
                .doctorId(r.getDoctor() != null ? r.getDoctor().getUserId() : null)
                .doctorName(r.getDoctor() != null ? r.getDoctor().getFullName() : null)
                .diagnosis(r.getDiagnosis())
                .treatmentNotes(r.getTreatmentNotes())
                .createdAt(r.getCreatedAt())
                .icd10Code(r.getIcd10Code())
                .icd10Name(r.getIcd10Name())
                .chiefComplaint(r.getChiefComplaint())
                .history(r.getHistory())
                .physicalExam(r.getPhysicalExam())
                .conclusion(r.getConclusion())
                .followUpDate(r.getFollowUpDate())
                .status(r.getStatus() != null ? r.getStatus().name() : null)
                .signedAt(r.getSignedAt())
                .signedByName(r.getSignedBy() != null ? r.getSignedBy().getFullName() : null)
                .temperature(r.getTemperature())
                .bpSystolic(r.getBpSystolic())
                .bpDiastolic(r.getBpDiastolic())
                .heartRate(r.getHeartRate())
                .respiratoryRate(r.getRespiratoryRate())
                .weight(r.getWeight())
                .height(r.getHeight())
                .bmi(r.getBmi())
                .spo2(r.getSpo2())
                .services(
                        medicalRecordServiceRepository.findAllByMedicalRecord_RecordId(r.getRecordId())
                                .stream()
                                .map(ms -> new ExaminationSummaryResponse.ExaminationServiceItem(
                                        ms.getService().getServiceId(),
                                        ms.getService().getName(),
                                        ms.getService().getCategory() != null
                                                ? ms.getService().getCategory().getDisplayName()
                                                : null,
                                        ms.getQuantity(),
                                        ms.getUnitPrice(),
                                        ms.getUnitPrice().multiply(BigDecimal.valueOf(ms.getQuantity())),
                                        ms.getNote()))
                                .collect(Collectors.toList()))
                .build();
    }

    /**
     * Soft-delete (lưu trữ) hồ sơ bệnh án — KHÔNG xóa cứng (Task 2.5).
     */
    @Transactional
    public void deleteRecord(UUID recordId) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + recordId));

        if (record.getStatus() == MedicalRecord.RecordStatus.LOCKED) {
            throw new com.example.demo.exception.RecordLockedException(
                    "Hồ sơ đã khóa, không thể lưu trữ/xóa");
        }
        if (Boolean.TRUE.equals(record.getIsDeleted())) {
            throw new IllegalArgumentException("Hồ sơ này đã được lưu trữ trước đó");
        }

        record.setIsDeleted(true);
        record.setDeletedAt(LocalDateTime.now());
        uidCurrentUser().ifPresent(record::setDeletedBy);
        medicalRecordRepository.save(record);
    }

    /**
     * Ký số hồ sơ (DRAFT → SIGNED). Sau khi ký, hồ sơ trở nên bất biến.
     */
    @Transactional
    public MedicalRecordDetailResponse sign(UUID recordId, User doctor) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + recordId));

        if (record.getStatus() != MedicalRecord.RecordStatus.DRAFT) {
            throw new com.example.demo.exception.RecordLockedException("Hồ sơ đã được ký hoặc đã bị khóa");
        }
        if ((record.getDiagnosis() == null || record.getDiagnosis().trim().isEmpty())
                && (record.getIcd10Code() == null || record.getIcd10Code().trim().isEmpty())) {
            throw new IllegalArgumentException(
                    "Hồ sơ bệnh án chưa có chẩn đoán, không thể ký hoàn tất");
        }

        record.setStatus(MedicalRecord.RecordStatus.SIGNED);
        record.setSignedBy(doctor);
        record.setSignedAt(LocalDateTime.now());
        record.setSignatureHash(buildSignatureHash(record));
        medicalRecordRepository.save(record);

        // Task 3.6 — Tự động đồng bộ hẹn tái khám nếu bác sĩ đã hẹn ngày
        followUpService.syncFromRecord(record);

        return getRecordDetail(recordId);
    }

    /**
     * Hoàn tất ca khám: bắt buộc hồ sơ có chẩn đoán, sau đó chuyển sang SIGNED.
     */
    @Transactional
    public MedicalRecordDetailResponse completeExamination(UUID queueId, User doctor) {
        Queue queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lượt khám"));
        MedicalRecord record = getOrCreateRecordForCurrentPatient(queue, doctor);

        if (record.getStatus() != MedicalRecord.RecordStatus.DRAFT) {
            return getRecordDetail(record.getRecordId());
        }
        if ((record.getDiagnosis() == null || record.getDiagnosis().trim().isEmpty())
                && (record.getIcd10Code() == null || record.getIcd10Code().trim().isEmpty())) {
            throw new IllegalArgumentException(
                    "Hồ sơ bệnh án chưa có chẩn đoán, không thể hoàn tất khám");
        }

        record.setStatus(MedicalRecord.RecordStatus.SIGNED);
        record.setSignedBy(doctor);
        record.setSignedAt(LocalDateTime.now());
        record.setSignatureHash(buildSignatureHash(record));
        medicalRecordRepository.save(record);

        // Task 3.6 — Tự động đồng bộ hẹn tái khám nếu bác sĩ đã hẹn ngày
        followUpService.syncFromRecord(record);

        return getRecordDetail(record.getRecordId());
    }

    /**
     * Khóa vĩnh viễn hồ sơ (SIGNED → LOCKED) — chỉ Admin.
     */
    @Transactional
    public MedicalRecordDetailResponse lock(UUID recordId, User admin) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ bệnh án với ID: " + recordId));
        record.setStatus(MedicalRecord.RecordStatus.LOCKED);
        medicalRecordRepository.save(record);
        return getRecordDetail(recordId);
    }

    /**
     * Khôi phục hồ sơ đã lưu trữ (soft-delete) — chỉ Admin.
     */
    @Transactional
    public void restore(UUID recordId) {
        int updated = medicalRecordRepository.restoreById(recordId);
        if (updated == 0) {
            throw new RuntimeException("Không tìm thấy hồ sơ đã lưu trữ với ID: " + recordId);
        }
    }

    private void assertEditable(MedicalRecord record) {
        if (record.getStatus() == MedicalRecord.RecordStatus.SIGNED
                || record.getStatus() == MedicalRecord.RecordStatus.LOCKED) {
            throw new com.example.demo.exception.RecordLockedException(
                    "Hồ sơ đã ký và bị khóa, không thể chỉnh sửa");
        }
    }

    private void validateIcd10(String code) {
        if (code != null && !code.trim().isEmpty()
                && !icd10Repository.existsByCodeAndIsActiveTrue(code.trim())) {
            throw new IllegalArgumentException("Mã ICD-10 không hợp lệ: " + code);
        }
    }

    private String resolveIcd10Code(String code) {
        return (code == null || code.trim().isEmpty()) ? null : code.trim().toUpperCase();
    }

    private String resolveIcd10Name(String code, String providedName) {
        if (providedName != null && !providedName.trim().isEmpty()) {
            return providedName.trim();
        }
        if (code == null || code.trim().isEmpty()) {
            return null;
        }
        return icd10Repository.findById(code.trim().toUpperCase())
                .map(com.example.demo.entity.Icd10::getNameVi)
                .orElse(providedName);
    }

    private String buildSignatureHash(MedicalRecord record) {
        try {
            String raw = String.valueOf(record.getRecordId()) + "|"
                    + (record.getDoctor() != null ? record.getDoctor().getUserId() : "") + "|"
                    + record.getDiagnosis() + "|" + record.getIcd10Code() + "|"
                    + LocalDateTime.now();
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private java.util.Optional<UUID> uidCurrentUser() {
        try {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext()
                    .getAuthentication();
            if (auth == null || auth.getName() == null || "anonymousUser".equals(auth.getName())) {
                return java.util.Optional.empty();
            }
            return userRepository.findByEmail(auth.getName()).map(User::getUserId);
        } catch (Exception e) {
            return java.util.Optional.empty();
        }
    }

    private String extractToken(String bearerToken) {
        if (bearerToken == null || !bearerToken.startsWith("Bearer ")) {
            throw new RuntimeException("Authorization token missing");
        }
        return bearerToken.substring(7);
    }

    // ============================== CHỨC NĂNG CHO BỆNH NHÂN ĐANG KHÁM
    // ==============================

    private MedicalRecord getOrCreateRecordForCurrentPatient(Queue queue, User doctor) {
        // 1. Tìm hồ sơ bệnh án gắn với lượt khám này (QueueID)
        return medicalRecordRepository.findByQueueId(queue.getQueueId())
                .orElseGet(() -> {
                    // 2. Nếu chưa có, tạo mới
                    Patient patient = queue.getPatient();
                    MedicalRecord newRecord = MedicalRecord.builder()
                            .doctor(doctor)
                            .patient(patient)
                            .patientName(patient.getFullName())
                            .diagnosis("")
                            .treatmentNotes("")
                            .createdAt(LocalDateTime.now())
                            .queueId(queue.getQueueId()) // ✅ LIÊN KẾT VỚI QUEUE
                            .build();
                    return medicalRecordRepository.save(newRecord);
                });
    }

    @Transactional
    public ExaminationSummaryResponse addServiceToCurrentExamination(UUID currentQueueId, String serviceId,
            Integer quantity, String note, User doctor) {
        Queue queue = queueRepository.findById(currentQueueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lượt khám"));

        com.example.demo.entity.Service service = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new RuntimeException("Dịch vụ không tồn tại"));

        MedicalRecord record = getOrCreateRecordForCurrentPatient(queue, doctor);
        assertEditable(record);

        MedicalRecordServiceEntity mrs = MedicalRecordServiceEntity.builder()
                .medicalRecord(record)
                .service(service)
                .quantity(quantity != null && quantity > 0 ? quantity : 1)
                .unitPrice(service.getPrice())
                .note(note)
                .build();

        medicalRecordServiceRepository.save(mrs);

        // Task 3.7 — Tự sinh charge vào hóa đơn nháp khi bác sĩ chỉ định dịch vụ
        try {
            billingService.addServiceCharge(record, service, mrs.getQuantity(), note, doctor);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MedicalRecordService.class)
                    .warn("⚠️ Không tự sinh được charge cho dịch vụ {}: {}", service.getServiceId(), e.getMessage());
        }

        return buildExaminationSummary(record.getRecordId());
    }

    @Transactional
    public ExaminationSummaryResponse addPrescriptionToCurrentExamination(UUID currentQueueId, String drugs,
            String instructions, User doctor) {
        Queue queue = queueRepository.findById(currentQueueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lượt khám"));

        MedicalRecord record = getOrCreateRecordForCurrentPatient(queue, doctor);

        AddPrescriptionRequest req = new AddPrescriptionRequest();
        req.setRecordId(record.getRecordId());
        req.setDrugs(drugs);
        req.setInstructions(instructions);
        addPrescriptionToRecord(req);

        return buildExaminationSummary(record.getRecordId());
    }

    @Transactional(readOnly = true)
    public ExaminationSummaryResponse getCurrentExaminationSummary(UUID currentQueueId, User doctor) {
        Queue queue = queueRepository.findById(currentQueueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lượt khám"));
        MedicalRecord record = getOrCreateRecordForCurrentPatient(queue, doctor);
        return buildExaminationSummary(record.getRecordId());
    }

    private ExaminationSummaryResponse buildExaminationSummary(UUID recordId) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hồ sơ"));

        List<MedicalRecordServiceEntity> services = medicalRecordServiceRepository
                .findAllByMedicalRecord_RecordId(recordId);

        var serviceItems = services.stream()
                .map(ms -> new ExaminationSummaryResponse.ExaminationServiceItem(
                        ms.getService().getServiceId(),
                        ms.getService().getName(),
                        ms.getService().getCategory().getDisplayName(),
                        ms.getQuantity(),
                        ms.getUnitPrice(),
                        ms.getUnitPrice().multiply(BigDecimal.valueOf(ms.getQuantity())),
                        ms.getNote()))
                .toList();

        BigDecimal total = serviceItems.stream()
                .map(ExaminationSummaryResponse.ExaminationServiceItem::totalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        PrescriptionResponse prescription = null;
        Optional<Prescription> presOpt = prescriptionRepository.findByRecordId(recordId);
        if (presOpt.isPresent()) {
            Prescription p = presOpt.get();
            prescription = toPrescriptionResponse(p, recordId);
        }

        ExaminationSummaryResponse.VitalsInfo vitals = new ExaminationSummaryResponse.VitalsInfo(
                record.getTemperature(),
                record.getBpSystolic(),
                record.getBpDiastolic(),
                record.getHeartRate(),
                record.getRespiratoryRate(),
                record.getWeight(),
                record.getHeight(),
                record.getBmi(),
                record.getSpo2());

        return new ExaminationSummaryResponse(
                record.getRecordId(),
                record.getPatient() != null ? record.getPatient().getPatientId() : null,
                record.getPatientName(),
                record.getDiagnosis(),
                record.getTreatmentNotes(),
                record.getCreatedAt(),
                prescription,
                serviceItems,
                total,
                record.getIcd10Code(),
                record.getIcd10Name(),
                record.getStatus() != null ? record.getStatus().name() : null,
                vitals,
                record.getChiefComplaint(),
                record.getHistory(),
                record.getPhysicalExam(),
                record.getConclusion(),
                record.getFollowUpDate());
    }

    // Trong MedicalRecordService.java
    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> getAllRecords() {
        return medicalRecordRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ==================== TÌM KIẾM LỊCH SỬ KHÁM THEO THÔNG TIN BỆNH NHÂN
    // ====================

    @Transactional(readOnly = true)
    public PatientHistorySearchResponse searchPatientHistory(String phone, String idNumber, String insuranceNumber) {
        List<MedicalRecord> records = null;
        Patient patient = null;

        // Ưu tiên tìm theo thứ tự: phone -> idNumber -> insuranceNumber
        if (phone != null && !phone.trim().isEmpty()) {
            records = medicalRecordRepository.findByPatientPhone(phone.trim());
            if (!records.isEmpty() && records.get(0).getPatient() != null) {
                patient = records.get(0).getPatient();
            } else {
                // Tìm patient trực tiếp nếu không có record
                patient = patientRepository.findByPhone(phone.trim()).orElse(null);
            }
        } else if (idNumber != null && !idNumber.trim().isEmpty()) {
            records = medicalRecordRepository.findByPatientIdNumber(idNumber.trim());
            if (!records.isEmpty() && records.get(0).getPatient() != null) {
                patient = records.get(0).getPatient();
            } else {
                patient = patientRepository.findByIdNumber(idNumber.trim()).orElse(null);
            }
        } else if (insuranceNumber != null && !insuranceNumber.trim().isEmpty()) {
            records = medicalRecordRepository.findByPatientInsuranceNumber(insuranceNumber.trim());
            if (!records.isEmpty() && records.get(0).getPatient() != null) {
                patient = records.get(0).getPatient();
            } else {
                patient = patientRepository.findByInsuranceNumber(insuranceNumber.trim()).orElse(null);
            }
        }

        // Nếu không tìm thấy bệnh nhân
        if (patient == null) {
            return PatientHistorySearchResponse.builder()
                    .medicalRecords(List.of())
                    .totalRecords(0)
                    .build();
        }

        // Nếu tìm thấy patient nhưng chưa có records, lấy records theo patientId
        if (records == null || records.isEmpty()) {
            records = medicalRecordRepository.findByPatient_PatientIdOrderByCreatedAtDesc(patient.getPatientId());
        }

        List<MedicalRecordResponse> recordResponses = records.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return PatientHistorySearchResponse.builder()
                .patientId(patient.getPatientId())
                .patientName(patient.getFullName())
                .phone(patient.getPhone())
                .idNumber(patient.getIdNumber())
                .insuranceNumber(patient.getInsuranceNumber())
                .email(patient.getEmail())
                .dob(patient.getDob())
                .gender(patient.getGender() != null ? patient.getGender().getLabel() : null)
                .address(patient.getAddress())
                .medicalRecords(recordResponses)
                .totalRecords(recordResponses.size())
                .build();
    }
}