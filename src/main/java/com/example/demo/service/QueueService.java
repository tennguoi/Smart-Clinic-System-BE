package com.example.demo.service;

import com.example.demo.dto.PublicQueueDisplayDTO;
import com.example.demo.dto.QueuePatientResponse;
import com.example.demo.dto.appointment.AppointmentCheckInDTO;
import com.example.demo.entity.*;
import com.example.demo.entity.Queue;
import com.example.demo.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QueueService {

    private final ServiceRepository serviceRepository;
    private final QueueRepository queueRepository;
    private final PatientRepository patientRepository;
    private final ExaminationRoomRepository examinationRoomRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final MedicalRecordServiceRepository medicalRecordServiceRepository;
    private final QueueCounterRepository queueCounterRepository;

    /** Giới hạn số mục trả về cho màn hình hiển thị công khai (TV sảnh) */
    private static final int DISPLAY_MAX_SERVING = 8;
    private static final int DISPLAY_MAX_WAITING = 24;

    // =================================================================
    // ✨ TÍNH NĂNG MỚI: TẠO HÀNG CHỜ TỪ LỊCH HẸN
    // =================================================================

    @Transactional
    public QueuePatientResponse createQueueFromAppointment(UUID appointmentId, Map<String, Object> additionalInfo) {
        // 1. Lấy thông tin appointment
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy lịch hẹn"));

        // 2. Kiểm tra trạng thái appointment
        if (appointment.getStatus() != Appointment.Status.Confirmed) {
            throw new RuntimeException("Lịch hẹn chưa được xác nhận");
        }

        // 3. Kiểm tra xem đã tạo queue cho appointment này chưa
        Optional<Queue> existingQueue = queueRepository.findByAppointmentId(appointmentId);
        if (existingQueue.isPresent()) {
            throw new RuntimeException("Lịch hẹn này đã được thêm vào hàng chờ");
        }

        // 4. Tìm hoặc tạo bệnh nhân từ thông tin appointment + additionalInfo
        Patient patient = patientRepository.findByPhone(appointment.getPhone())
                .orElseGet(() -> createPatientFromAppointment(appointment, additionalInfo));

        // Nếu bệnh nhân đã tồn tại, cập nhật thông tin bổ sung
        if (additionalInfo != null && patientRepository.findByPhone(appointment.getPhone()).isPresent()) {
            updatePatientFromAdditionalInfo(patient, additionalInfo);
        }

        // 5. Xác định mức độ ưu tiên
        Queue.Priority priority = Queue.Priority.Normal;
        if (additionalInfo != null && additionalInfo.containsKey("priority")) {
            priority = determinePriority((String) additionalInfo.get("priority"));
        }

        // 6. Tạo Queue
        Queue queue = Queue.builder()
                .queueNumber(issueNextQueueNumber("A"))
                .patient(patient)
                .appointment(appointment)
                .priority(priority)
                .status(Queue.QueueStatus.Waiting)
                .checkInTime(LocalDateTime.now())
                .build();

        Queue savedQueue = queueRepository.save(queue);

        // 6b. Check-in thành công → cập nhật vòng đời appointment sang CHECKED_IN (Task 2.3)
        appointment.setStatus(Appointment.Status.CheckedIn);
        appointment.setCheckInAt(LocalDateTime.now());
        appointmentRepository.save(appointment);

        // 7. Gợi ý phòng — TUYỆT ĐỐI không tự động chuyển InProgress (Task 2.4).
        // Bệnh nhân chỉ chuyển "Đang khám" khi bác sĩ bấm "Gọi bệnh nhân kế tiếp".
        ExaminationRoom bestRoom = findBestRoomForAssignment();
        if (bestRoom != null) {
            savedQueue.setAssignedRoom(bestRoom);
            savedQueue = queueRepository.save(savedQueue);
        }

        return mapToDto(savedQueue);
    }

    private Patient createPatientFromAppointment(Appointment appointment, Map<String, Object> additionalInfo) {
        Patient patient = new Patient();
        patient.setFullName(appointment.getPatientName());
        patient.setPhone(appointment.getPhone());
        patient.setEmail(appointment.getEmail());
        patient.setNotes(appointment.getNotes());

        if (additionalInfo != null) {
            updatePatientFromAdditionalInfo(patient, additionalInfo);
        } else {
            patient.setGender(Patient.Gender.other);
            patient.setDob(java.time.LocalDate.now().minusYears(30));
        }

        return patientRepository.save(patient);
    }

    private void updatePatientFromAdditionalInfo(Patient patient, Map<String, Object> additionalInfo) {
        if (additionalInfo.containsKey("dob")) {
            String dobStr = (String) additionalInfo.get("dob");
            patient.setDob(java.time.LocalDate.parse(dobStr));
        }

        if (additionalInfo.containsKey("gender")) {
            String genderStr = (String) additionalInfo.get("gender");
            patient.setGender(safeParseGender(genderStr));
        }

        if (additionalInfo.containsKey("address")) {
            patient.setAddress((String) additionalInfo.get("address"));
        }

        if (additionalInfo.containsKey("idNumber")) {
            patient.setIdNumber((String) additionalInfo.get("idNumber"));
        }

        if (additionalInfo.containsKey("insuranceNumber")) {
            patient.setInsuranceNumber((String) additionalInfo.get("insuranceNumber"));
        }

        patientRepository.save(patient);
    }

    public List<AppointmentCheckInDTO> getTodayConfirmedAppointments() {
        LocalDateTime startOfDay = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0);
        LocalDateTime endOfDay = LocalDateTime.now().withHour(23).withMinute(59).withSecond(59);

        // Task 3.4 — 1 query nạp appointment + services (JOIN FETCH), 1 query kiểm tra hasCheckedIn
        List<Appointment> appointments = appointmentRepository
                .findByStatusAndTimeWithServices(Appointment.Status.Confirmed, startOfDay, endOfDay);

        List<UUID> appointmentIds = appointments.stream().map(Appointment::getAppointmentId).toList();
        Set<UUID> checkedInIds = appointmentIds.isEmpty() ? Set.of()
                : new HashSet<>(queueRepository.findAppointmentIdsInQueues(appointmentIds));

        return appointments.stream()
                .map(apt -> {
                    boolean hasQueue = checkedInIds.contains(apt.getAppointmentId());

                    // XỬ LÝ DỊCH VỤ (ManyToMany chuẩn hóa — Task 2.8, đã fetch sẵn)
                    List<AppointmentCheckInDTO.ServiceInfo> serviceList = new ArrayList<>();
                    if (apt.getServices() != null && !apt.getServices().isEmpty()) {
                        serviceList = apt.getServices().stream()
                                .map(s -> AppointmentCheckInDTO.ServiceInfo.builder()
                                        .serviceId(s.getServiceId().toString())
                                        .name(s.getName())
                                        .build())
                                .toList();
                    }

                    return AppointmentCheckInDTO.builder()
                            .appointmentId(apt.getAppointmentId())
                            .appointmentCode(apt.getAppointmentCode())
                            .patientName(apt.getPatientName())
                            .phone(apt.getPhone())
                            .email(apt.getEmail())
                            .appointmentTime(apt.getAppointmentTime())
                            .notes(apt.getNotes())
                            .hasCheckedIn(hasQueue)
                            .services(serviceList)
                            .dob(apt.getDob())
                            .idNumber(apt.getIdNumber())
                            .build();
                })
                .sorted(Comparator.comparing(AppointmentCheckInDTO::getAppointmentTime))
                .collect(Collectors.toList());
    }

    // =================================================================
    // THÊM BỆNH NHÂN MỚI - CẢI TIẾN
    // =================================================================

    @Transactional
    public QueuePatientResponse addQueuePatient(QueuePatientResponse dto) {
        // 1. Kiểm tra bệnh nhân đã tồn tại theo các tiêu chí
        Patient existingPatient = null;
        String duplicateField = null;

        // Ưu tiên kiểm tra theo thứ tự: Phone -> CCCD -> BHYT
        if (dto.getPhone() != null && !dto.getPhone().isBlank()) {
            existingPatient = patientRepository.findByPhone(dto.getPhone()).orElse(null);
            if (existingPatient != null)
                duplicateField = "phone";
        }

        if (existingPatient == null && dto.getIdNumber() != null && !dto.getIdNumber().isBlank()) {
            existingPatient = patientRepository.findByIdNumber(dto.getIdNumber()).orElse(null);
            if (existingPatient != null)
                duplicateField = "idNumber";
        }

        if (existingPatient == null && dto.getInsuranceNumber() != null && !dto.getInsuranceNumber().isBlank()) {
            existingPatient = patientRepository.findByInsuranceNumber(dto.getInsuranceNumber()).orElse(null);
            if (existingPatient != null)
                duplicateField = "insuranceNumber";
        }

        // 2. Nếu tìm thấy bệnh nhân đã tồn tại VÀ request KHÔNG có flag forceCreate
        // → Trả về thông tin bệnh nhân cũ với cờ existingPatientFound
        if (existingPatient != null) {
            return QueuePatientResponse.builder()
                    .existingPatientFound(true)
                    .duplicateField(duplicateField)
                    .patientId(existingPatient.getPatientId())
                    .patientName(existingPatient.getFullName())
                    .phone(existingPatient.getPhone())
                    .email(existingPatient.getEmail())
                    .dob(existingPatient.getDob())
                    .gender(existingPatient.getGender() != null ? existingPatient.getGender().getLabel() : null)
                    .address(existingPatient.getAddress())
                    .idNumber(existingPatient.getIdNumber())
                    .insuranceNumber(existingPatient.getInsuranceNumber())
                    .notes(existingPatient.getNotes())
                    .build();
        }

        // 3. Không tìm thấy bệnh nhân trùng → Tạo mới
        Patient patient = createNewPatient(dto);

        // 4. Xác định mức độ ưu tiên
        Queue.Priority priority = determinePriority(dto.getPriority());

        // 5. Tạo Queue
        Queue queue = Queue.builder()
                .queueNumber(issueNextQueueNumber("N"))
                .patient(patient)
                .priority(priority)
                .status(Queue.QueueStatus.Waiting)
                .checkInTime(LocalDateTime.now())
                .build();

        Queue savedQueue = queueRepository.save(queue);

        // 6. Tự động phân phòng tốt nhất
        ExaminationRoom bestRoom = findBestRoomForAssignment();
        if (bestRoom != null) {
            // CHỈ gợi ý phòng — TUYỆT ĐỐI không tự động chuyển InProgress (Task 2.4).
            // Bệnh nhân chỉ chuyển "Đang khám" khi bác sĩ bấm "Gọi bệnh nhân kế tiếp".
            savedQueue.setAssignedRoom(bestRoom);
            savedQueue = queueRepository.save(savedQueue);
        }

        return mapToDto(savedQueue);
    }

    @Transactional
    public QueuePatientResponse addQueuePatientWithExisting(QueuePatientResponse dto, boolean useExistingInfo) {
        // Tìm bệnh nhân đã tồn tại
        Patient existingPatient = null;

        if (dto.getPhone() != null && !dto.getPhone().isBlank()) {
            existingPatient = patientRepository.findByPhone(dto.getPhone()).orElse(null);
        }
        if (existingPatient == null && dto.getIdNumber() != null && !dto.getIdNumber().isBlank()) {
            existingPatient = patientRepository.findByIdNumber(dto.getIdNumber()).orElse(null);
        }
        if (existingPatient == null && dto.getInsuranceNumber() != null && !dto.getInsuranceNumber().isBlank()) {
            existingPatient = patientRepository.findByInsuranceNumber(dto.getInsuranceNumber()).orElse(null);
        }

        Patient patient;
        if (existingPatient != null) {
            if (useExistingInfo) {
                patient = existingPatient;
            } else {
                patient = updateExistingPatient(existingPatient, dto);
            }
        } else {
            patient = createNewPatient(dto);
        }

        Queue.Priority priority = determinePriority(dto.getPriority());
        Queue queue = Queue.builder()
                .queueNumber(issueNextQueueNumber("N"))
                .patient(patient)
                .priority(priority)
                .status(Queue.QueueStatus.Waiting)
                .checkInTime(LocalDateTime.now())
                .build();

        Queue savedQueue = queueRepository.save(queue);

        ExaminationRoom bestRoom = findBestRoomForAssignment();
        if (bestRoom != null) {
            // CHỈ gợi ý phòng — TUYỆT ĐỐI không tự động chuyển InProgress (Task 2.4).
            // Bệnh nhân chỉ chuyển "Đang khám" khi bác sĩ bấm "Gọi bệnh nhân kế tiếp".
            savedQueue.setAssignedRoom(bestRoom);
            savedQueue = queueRepository.save(savedQueue);
        }

        return mapToDto(savedQueue);
    }

    private Patient updateExistingPatient(Patient patient, QueuePatientResponse dto) {
        Optional.ofNullable(dto.getPatientName()).ifPresent(patient::setFullName);
        Optional.ofNullable(dto.getEmail()).ifPresent(patient::setEmail);
        Optional.ofNullable(dto.getAddress()).ifPresent(patient::setAddress);
        Optional.ofNullable(dto.getDob()).ifPresent(patient::setDob);
        Optional.ofNullable(dto.getGender()).ifPresent(g -> patient.setGender(safeParseGender(g)));
        Optional.ofNullable(dto.getNotes()).ifPresent(patient::setNotes);
        Optional.ofNullable(dto.getIdNumber()).ifPresent(patient::setIdNumber);
        Optional.ofNullable(dto.getInsuranceNumber()).ifPresent(patient::setInsuranceNumber);
        return patientRepository.save(patient);
    }

    private Queue.Priority determinePriority(String priorityStr) {
        if (priorityStr == null || priorityStr.isBlank()) {
            return Queue.Priority.Normal;
        }
        try {
            return Queue.Priority.valueOf(priorityStr);
        } catch (Exception e) {
            return Queue.Priority.Normal;
        }
    }

    // =================================================================
    // LẤY DỮ LIỆU - CẢI TIẾN XẾP HÀNG
    // =================================================================

    public List<QueuePatientResponse> getAllWaitingPatients() {
        List<Queue> queues = queueRepository.findByStatusInOrderByPriorityAscCheckInTimeAsc(
                List.of(Queue.QueueStatus.Waiting, Queue.QueueStatus.InProgress));

        return queues.stream()
                .sorted(this::compareQueuePriority)
                .collect(Collectors.collectingAndThen(Collectors.toList(), this::mapToDtos));
    }

   private int compareQueuePriority(Queue q1, Queue q2) {
    int p1 = getPriorityValue(q1.getPriority());
    int p2 = getPriorityValue(q2.getPriority());
    
    int priorityCompare = Integer.compare(p1, p2);
    if (priorityCompare != 0) {
        return priorityCompare; 
    }
    
    // Nếu cùng độ ưu tiên, sắp xếp theo thời gian check-in
    return q1.getCheckInTime().compareTo(q2.getCheckInTime());
}

private int getPriorityValue(Queue.Priority priority) {
    if (priority == null) return 3;
    switch (priority) {
        case Emergency: return 1;
        case Urgent: return 2;
        case Normal: return 3;
        default: return 3;
    }
}

public List<QueuePatientResponse> getWaitingPatientsByRoomSorted(UUID roomId) {
    List<Queue> queues = queueRepository
            .findByAssignedRoom_RoomIdAndStatusOrderByPriorityAscCheckInTimeAsc(
                    roomId, Queue.QueueStatus.Waiting);

    // Sắp xếp lại theo đúng thứ tự: Emergency(1) -> Urgent(2) -> Normal(3)
    return queues.stream()
            .sorted(this::compareQueuePriority)
            .collect(Collectors.collectingAndThen(Collectors.toList(), this::mapToDtos));
}
    public List<QueuePatientResponse> getWaitingPatientsByRoom(UUID roomId) {
        List<Queue> queues = queueRepository
                .findByAssignedRoom_RoomIdAndStatusOrderByPriorityAscCheckInTimeAsc(
                        roomId, Queue.QueueStatus.Waiting);

        return queues.stream()
                .sorted(this::compareQueuePriority)
                .collect(Collectors.collectingAndThen(Collectors.toList(), this::mapToDtos));
    }

    // =================================================================
    // BÁC SĨ GỌI BỆNH NHÂN TIẾP THEO
    // =================================================================

    @Transactional
    public QueuePatientResponse callNextPatient(UUID roomId) {
        ExaminationRoom room = examinationRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));

        if (room.getCurrentQueueId() != null) {
            completeCurrentPatient(room);
        }

        List<Queue> waiting = queueRepository
                .findByAssignedRoom_RoomIdAndStatusOrderByPriorityAscCheckInTimeAsc(
                        roomId, Queue.QueueStatus.Waiting);

        if (waiting.isEmpty()) {
            throw new RuntimeException("Không còn bệnh nhân chờ");
        }

        Queue next = waiting.stream()
                .sorted(this::compareQueuePriority)
                .findFirst()
                .orElseThrow();

        startExamination(next, room);
        return mapToDto(next);
    }

    // =================================================================
    // HELPER METHODS
    // =================================================================

    private Patient createNewPatient(QueuePatientResponse dto) {
        Patient p = new Patient();
        p.setFullName(dto.getPatientName());
        p.setPhone(dto.getPhone());
        p.setEmail(dto.getEmail());
        p.setAddress(dto.getAddress());
        p.setDob(dto.getDob());
        p.setIdNumber(dto.getIdNumber());
        p.setInsuranceNumber(dto.getInsuranceNumber());
        p.setNotes(dto.getNotes());
        p.setGender(safeParseGender(dto.getGender()));
        return patientRepository.save(p);
    }

    private Patient.Gender safeParseGender(String gender) {
        if (gender == null || gender.isBlank())
            return Patient.Gender.other;
        try {
            return Patient.Gender.valueOf(gender.trim().toLowerCase());
        } catch (Exception e) {
            return Patient.Gender.other;
        }
    }

    private ExaminationRoom findBestRoomForAssignment() {
        List<ExaminationRoom> activeRooms = examinationRoomRepository
                .findByIsActiveTrueAndDoctorNotNullOrderByRoomNameAsc();

        if (activeRooms.isEmpty())
            return null;

        return activeRooms.stream()
                .min(Comparator.comparingLong(
                        room -> queueRepository.countByAssignedRoomAndStatus(room, Queue.QueueStatus.Waiting)))
                .orElse(null);
    }

    private void startExamination(Queue queue, ExaminationRoom room) {
        queue.setStatus(Queue.QueueStatus.InProgress);
        queue.setStartTime(LocalDateTime.now());
        room.setCurrentQueueId(queue.getQueueId());
        room.setStatus(ExaminationRoom.RoomStatus.Occupied);

        queueRepository.save(queue);
        examinationRoomRepository.save(room);
    }

    private void completeCurrentPatient(ExaminationRoom room) {
        Queue current = queueRepository.findById(room.getCurrentQueueId()).orElse(null);
        if (current != null) {
            current.setStatus(Queue.QueueStatus.Completed);
            current.setEndTime(LocalDateTime.now());
            queueRepository.save(current);
        }

        room.setCurrentQueueId(null);
        room.setStatus(ExaminationRoom.RoomStatus.Available);
        examinationRoomRepository.save(room);
    }

    /**
     * Task 3.2 — Cấp số thứ tự ATOMIC qua bảng queue_counters (khóa dòng InnoDB).
     * Không thể trùng số dù nhiều tiếp tân cấp số cùng lúc; tự reset về 001 mỗi ngày mới.
     * Prefix: "A" = check-in từ lịch hẹn, "N" = bệnh nhân vãng lai (ngoại trú).
     */
    private String issueNextQueueNumber(String prefix) {
        LocalDate today = LocalDate.now();
        queueCounterRepository.upsertCounter(prefix, today);
        Integer lastNumber = queueCounterRepository.getLastNumber(prefix, today);
        if (lastNumber == null) {
            // Phòng hờ cực hiếm (sync giữa 2 statement) — dùng 1
            lastNumber = 1;
        }
        return prefix + String.format("%03d", lastNumber);
    }

    public QueuePatientResponse mapToDto(Queue queue) {
        if (queue == null) {
            return null;
        }
        return mapToDtos(List.of(queue)).get(0);
    }

    /**
     * Task 3.4 — Map hàng loạt queue sang DTO với SỐ LƯỢNG QUERY CỐ ĐỊNH (không N+1):
     * 1 query nạp queue + patient + phòng + bác sĩ + lịch hẹn (JOIN FETCH),
     * 1 query nạp bệnh án theo queueIds, 1 query nạp dịch vụ lâm sàng theo recordIds.
     * Trước đó: mỗi queue tốn 4-6 query riêng lẻ (50 hàng chờ → 250+ query).
     */
    public List<QueuePatientResponse> mapToDtos(List<Queue> queues) {
        if (queues == null || queues.isEmpty()) {
            return List.of();
        }

        List<UUID> queueIds = queues.stream().map(Queue::getQueueId).filter(Objects::nonNull).toList();

        // 1 query — nạp đủ graph quan hệ
        Map<UUID, Queue> fullById = queueRepository.findAllWithDetailsByIds(queueIds).stream()
                .collect(Collectors.toMap(Queue::getQueueId, q -> q, (a, b) -> a));

        // 1 query — bệnh án liên quan theo queueId
        Map<UUID, UUID> queueIdToRecordId = new HashMap<>();
        if (!queueIds.isEmpty()) {
            for (MedicalRecord record : medicalRecordRepository.findByQueueIdIn(queueIds)) {
                if (record.getQueueId() != null) {
                    queueIdToRecordId.putIfAbsent(record.getQueueId(), record.getRecordId());
                }
            }
        }

        // 1 query — dịch vụ lâm sàng kèm thông tin service (JOIN FETCH)
        Map<UUID, List<MedicalRecordServiceEntity>> servicesByRecordId = new HashMap<>();
        if (!queueIdToRecordId.isEmpty()) {
            servicesByRecordId = medicalRecordServiceRepository
                    .findAllByRecordIdsWithService(queueIdToRecordId.values()).stream()
                    .collect(Collectors.groupingBy(ms -> ms.getMedicalRecord().getRecordId()));
        }

        List<QueuePatientResponse> responses = new ArrayList<>(queues.size());
        for (Queue queue : queues) {
            Queue enriched = fullById.getOrDefault(queue.getQueueId(), queue);
            UUID recordId = queueIdToRecordId.get(queue.getQueueId());
            List<com.example.demo.dto.ExaminationSummaryResponse.ExaminationServiceItem> services =
                    recordId == null ? List.of() : toServiceItems(
                            servicesByRecordId.getOrDefault(recordId, List.of()));
            responses.add(buildResponse(enriched, services));
        }
        return responses;
    }

    private List<com.example.demo.dto.ExaminationSummaryResponse.ExaminationServiceItem> toServiceItems(
            List<MedicalRecordServiceEntity> medicalRecordServices) {
        return medicalRecordServices.stream()
                .map(ms -> new com.example.demo.dto.ExaminationSummaryResponse.ExaminationServiceItem(
                        ms.getService().getServiceId(),
                        ms.getService().getName(),
                        ms.getService().getCategory() != null ? ms.getService().getCategory().getDisplayName() : null,
                        ms.getQuantity(),
                        ms.getUnitPrice(),
                        ms.getUnitPrice().multiply(java.math.BigDecimal.valueOf(ms.getQuantity())),
                        ms.getNote()))
                .collect(java.util.stream.Collectors.toList());
    }

    private QueuePatientResponse buildResponse(Queue queue,
            List<com.example.demo.dto.ExaminationSummaryResponse.ExaminationServiceItem> services) {
        Patient p = queue.getPatient();
        ExaminationRoom room = queue.getAssignedRoom();
        Appointment appointment = queue.getAppointment();

        var builder = QueuePatientResponse.builder()
                .queueId(queue.getQueueId())
                .queueNumber(queue.getQueueNumber())
                .priority(queue.getPriority() != null ? queue.getPriority().getLabel() : "Normal")
                .status(queue.getStatus() != null ? queue.getStatus().getLabel() : "Chờ khám")
                .checkInTime(queue.getCheckInTime() != null ? queue.getCheckInTime().toString() : null)
                .patientId(p.getPatientId())
                .patientName(p.getFullName())
                .phone(p.getPhone())
                .email(p.getEmail())
                .dob(p.getDob())
                .gender(p.getGender() != null ? p.getGender().getLabel() : null)
                .address(p.getAddress())
                .idNumber(p.getIdNumber())
                .insuranceNumber(p.getInsuranceNumber())
                .notes(p.getNotes())
                .hasAppointment(appointment != null)
                .services(services);

        if (room != null) {
            builder.roomId(room.getRoomId())
                    .roomName(room.getRoomName())
                    .doctorName(room.getDoctor() != null ? room.getDoctor().getFullName() : null);
        }

        if (appointment != null) {
            builder.appointmentCode(appointment.getAppointmentCode());
        }

        return builder.build();
    }

    // =================================================================
    // CÁC PHƯƠNG THỨC KHÁC (API CŨ)
    // =================================================================

    public Optional<QueuePatientResponse> getQueueById(UUID queueId) {
        return queueRepository.findById(queueId).map(this::mapToDto);
    }

    public List<QueuePatientResponse> getWaitingPatients() {
        return getAllWaitingPatients();
    }

    public List<QueuePatientResponse> getUnassignedWaitingPatients() {
        return List.of();
    }

    public List<QueuePatientResponse> getCompletedQueues() {
        return mapToDtos(queueRepository.findByStatusOrderByEndTimeDesc(Queue.QueueStatus.Completed));
    }

    @Transactional
    public QueuePatientResponse updateQueueStatus(UUID queueId, String status) {
        Queue queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hàng đợi"));

        Queue.QueueStatus newStatus = Queue.QueueStatus.valueOf(status);
        queue.setStatus(newStatus);
        queueRepository.save(queue);

        if (newStatus == Queue.QueueStatus.Completed) {
            ExaminationRoom room = queue.getAssignedRoom();
            if (room != null && queueId.equals(room.getCurrentQueueId())) {
                room.setCurrentQueueId(null);
                room.setStatus(ExaminationRoom.RoomStatus.Available);
                examinationRoomRepository.save(room);
            }
        }

        return mapToDto(queue);
    }

    @Transactional
    public boolean deleteQueuePatient(UUID queueId) {
        return queueRepository.findById(queueId)
                .map(queue -> {
                    queueRepository.delete(queue);
                    return true;
                })
                .orElse(false);
    }

    @Transactional
    public QueuePatientResponse updateQueuePatient(UUID queueId, QueuePatientResponse dto) {
        Queue queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hàng đợi"));

        if (dto.getPriority() != null) {
            queue.setPriority(determinePriority(dto.getPriority()));
        }

        Patient patient = queue.getPatient();
        Optional.ofNullable(dto.getPatientName()).ifPresent(patient::setFullName);
        Optional.ofNullable(dto.getPhone()).ifPresent(patient::setPhone);
        Optional.ofNullable(dto.getEmail()).ifPresent(patient::setEmail);
        Optional.ofNullable(dto.getAddress()).ifPresent(patient::setAddress);
        Optional.ofNullable(dto.getDob()).ifPresent(patient::setDob);
        Optional.ofNullable(dto.getGender()).ifPresent(g -> patient.setGender(safeParseGender(g)));
        Optional.ofNullable(dto.getNotes()).ifPresent(patient::setNotes);
        Optional.ofNullable(dto.getIdNumber()).ifPresent(patient::setIdNumber);
        Optional.ofNullable(dto.getInsuranceNumber()).ifPresent(patient::setInsuranceNumber);

        patientRepository.save(patient);
        return mapToDto(queue);
    }

    public List<QueuePatientResponse> searchQueue(String phone, String status) {
        List<Queue> queues = (status == null || status.isBlank())
                ? queueRepository.findAll()
                : queueRepository.findByStatus(Queue.QueueStatus.valueOf(status.trim().toUpperCase()));

        List<UUID> queueIds = queues.stream().map(Queue::getQueueId).toList();
        Map<UUID, Queue> fullById = queueIds.isEmpty() ? Map.of()
                : queueRepository.findAllWithDetailsByIds(queueIds).stream()
                        .collect(Collectors.toMap(Queue::getQueueId, q -> q, (a, b) -> a));

        return queues.stream()
                .map(q -> fullById.getOrDefault(q.getQueueId(), q))
                .filter(q -> phone == null || (q.getPatient() != null && q.getPatient().getPhone().contains(phone)))
                .sorted(this::compareQueuePriority)
                .collect(Collectors.collectingAndThen(Collectors.toList(), this::mapToDtos));
    }
    public Page<QueuePatientResponse> getWaitingPatientsByRoomSortedPaginated(UUID roomId, Pageable pageable) {
    // Lấy tất cả bệnh nhân chờ
    List<Queue> allQueues = queueRepository
            .findByAssignedRoom_RoomIdAndStatusOrderByPriorityAscCheckInTimeAsc(
                    roomId, Queue.QueueStatus.Waiting);

    // Sắp xếp theo đúng thứ tự ưu tiên
    List<Queue> sortedQueues = allQueues.stream()
            .sorted(this::compareQueuePriority)
            .toList();

    // Tính toán phân trang — chỉ map DTO cho trang hiện tại (Task 3.4)
    int start = (int) pageable.getOffset();
    int end = Math.min((start + pageable.getPageSize()), sortedQueues.size());

    List<QueuePatientResponse> pagedContent = start >= sortedQueues.size()
            ? List.of()
            : mapToDtos(sortedQueues.subList(start, end));

    // Trả về Page object
    return new PageImpl<>(pagedContent, pageable, sortedQueues.size());
}

    // =================================================================
    // ✨ MÀN HÌNH HIỂN THỊ CÔNG KHAI (TV sảnh): GET /api/public/display/queue
    // =================================================================

    /**
     * Tổng hợp dữ liệu cho bảng hiển thị hàng chờ ở sảnh (không cần đăng nhập):
     * - nowServing: các số đang được khám (InProgress), kèm phòng + bác sĩ + tên đã che.
     * - waiting: các số đang chờ, sắp theo ưu tiên rồi tới giờ check-in, tối đa 24 số.
     * Chỉ expose dữ liệu tối thiểu, an toàn cho màn hình đặt ở nơi công cộng.
     *
     * @param includePatientName false = ẩn hẳn tên bệnh nhân (dù đã che) khỏi response
     */
    @Transactional(readOnly = true)
    public PublicQueueDisplayDTO getPublicDisplayBoard(boolean includePatientName) {
        // 1. Đang khám — nạp đủ quan hệ (phòng + bác sĩ + bệnh nhân) bằng batch fetch chống N+1
        List<UUID> inProgressIds = queueRepository.findByStatus(Queue.QueueStatus.InProgress)
                .stream().map(Queue::getQueueId).toList();

        List<PublicQueueDisplayDTO.ServingEntry> nowServing = inProgressIds.isEmpty()
                ? List.of()
                : queueRepository.findAllWithDetailsByIds(inProgressIds).stream()
                        .filter(q -> q.getAssignedRoom() != null)
                        .sorted(Comparator.comparing(
                                q -> q.getAssignedRoom().getRoomName(),
                                Comparator.nullsLast(Comparator.naturalOrder())))
                        .limit(DISPLAY_MAX_SERVING)
                        .map(q -> new PublicQueueDisplayDTO.ServingEntry(
                                q.getQueueNumber(),
                                q.getAssignedRoom().getRoomName(),
                                q.getAssignedRoom().getDoctor() != null
                                        ? q.getAssignedRoom().getDoctor().getFullName()
                                        : null,
                                includePatientName
                                        ? maskName(q.getPatient() != null ? q.getPatient().getFullName() : null)
                                        : null,
                                q.getPriority() != null ? q.getPriority().name() : null))
                        .toList();

        // 2. Đang chờ — đã sắp theo ưu tiên + giờ check-in từ repository
        List<Queue> waitingQueues = queueRepository.findWaitingQueuesOrderedByPriority();
        List<PublicQueueDisplayDTO.WaitingEntry> waiting = waitingQueues.stream()
                .limit(DISPLAY_MAX_WAITING)
                .map(q -> new PublicQueueDisplayDTO.WaitingEntry(
                        q.getQueueNumber(),
                        q.getPriority() != null ? q.getPriority().name() : null))
                .toList();

        return new PublicQueueDisplayDTO(nowServing, waiting, waitingQueues.size());
    }

    /**
     * Che họ tên cho màn hình công khai: giữ họ + chữ cái đầu tên.
     * "Nguyễn Văn An" -> "Nguyễn A."; tên một từ -> "A."
     */
    private String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] words = fullName.trim().split("\\s+");
        if (words.length == 1) {
            return words[0].charAt(0) + ".";
        }
        return words[0] + " " + words[words.length - 1].charAt(0) + ".";
    }

}