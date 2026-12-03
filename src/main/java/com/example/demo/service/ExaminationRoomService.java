package com.example.demo.service;

import com.example.demo.dto.ApiResponse;
import com.example.demo.dto.AssignRoomRequest;
import com.example.demo.dto.QueuePatientResponse;
import com.example.demo.dto.RoomResponse;
import com.example.demo.dto.doctor.DoctorSimpleResponse;
import com.example.demo.dto.ExaminationRoomRequest;
import com.example.demo.dto.ExaminationRoomResponse;
import com.example.demo.entity.ExaminationRoom;
import com.example.demo.entity.Queue;
import com.example.demo.entity.User;
import com.example.demo.entity.UserRole;
import com.example.demo.repository.ExaminationRoomRepository;
import com.example.demo.repository.QueueRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.UserRoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Nguồn xử lý phòng khám DUY NHẤT (Task 2.4 — đã hợp nhất RoomService vào đây).
 *
 * Chứa toàn bộ nghiệp vụ: CRUD phòng, gán bác sĩ, phân bệnh nhân vào phòng,
 * gọi bệnh nhân kế tiếp, hoàn tất khám, hủy phân phòng, thống kê.
 *
 * Luồng trạng thái chuẩn:
 * - Phân phòng (assign): chỉ gán phòng cho queue, queue GIỮ Waiting, phòng KHÔNG đổi Occupied.
 * - Gọi khám (call-next): queue → InProgress, phòng → Occupied.
 * - Hoàn tất (complete): queue → Completed, phòng → Available.
 */
@Service
@Transactional
public class ExaminationRoomService {

    @Autowired
    private ExaminationRoomRepository roomRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private QueueRepository queueRepository;

    @Autowired
    @Lazy
    private QueueService queueService;

    public List<ExaminationRoomResponse> getAllRooms() {
        return roomRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<ExaminationRoomResponse> getActiveRooms() {
        return roomRepository.findByIsActiveTrue().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Lấy danh sách phòng sẵn sàng để phân phòng
     * Chỉ trả về phòng: có bác sĩ, đang active, và status = Available
     */
    public List<ExaminationRoomResponse> getAvailableRoomsForAssignment() {
        return roomRepository.findByIsActiveTrue().stream()
                .filter(room -> room.getDoctor() != null)
                .filter(room -> room.getStatus() == ExaminationRoom.RoomStatus.Available)
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Lấy phòng active của một bác sĩ cụ thể (nếu có)
     * Dùng để đề xuất phòng mặc định khi phân phòng
     */
    public Optional<ExaminationRoomResponse> getRoomByDoctorId(UUID doctorId) {
        return roomRepository.findByDoctorIdAndIsActiveTrue(doctorId)
                .map(this::toResponse);
    }

    public List<ExaminationRoomResponse> getRoomsByStatus(String status) {
        ExaminationRoom.RoomStatus roomStatus = ExaminationRoom.RoomStatus.valueOf(status);
        return roomRepository.findByStatus(roomStatus).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<ExaminationRoomResponse> searchRooms(String keyword) {
        return roomRepository.searchActiveRooms(keyword).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public ExaminationRoomResponse getRoomById(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám với ID: " + roomId));
        return toResponse(room);
    }

    public ExaminationRoomResponse createRoom(ExaminationRoomRequest request) {
        if (roomRepository.findByRoomName(request.getRoomName()).isPresent()) {
            throw new RuntimeException("Tên phòng khám đã tồn tại: " + request.getRoomName());
        }

        ExaminationRoom room = ExaminationRoom.builder()
                .roomName(request.getRoomName())
                .currentQueueId(request.getCurrentQueueId())
                .status(ExaminationRoom.RoomStatus.valueOf(request.getStatus()))
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .build();

        if (request.getDoctorId() != null) {
            User doctor = userRepository.findById(request.getDoctorId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy bác sĩ với ID: " + request.getDoctorId()));
            
            List<ExaminationRoom> existingRooms = roomRepository.findActiveRoomsByDoctorId(doctor.getUserId());
            if (!existingRooms.isEmpty()) {
                for (ExaminationRoom oldRoom : existingRooms) {
                    oldRoom.setDoctor(null);
                    roomRepository.save(oldRoom);
                }
            }
            
            room.setDoctor(doctor);
        }

        room = roomRepository.save(room);
        return toResponse(room);
    }

    public ExaminationRoomResponse updateRoom(UUID roomId, ExaminationRoomRequest request) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám với ID: " + roomId));

        if (!room.getRoomName().equals(request.getRoomName())) {
            if (roomRepository.findByRoomName(request.getRoomName()).isPresent()) {
                throw new RuntimeException("Tên phòng khám đã tồn tại: " + request.getRoomName());
            }
        }

        room.setRoomName(request.getRoomName());
        room.setCurrentQueueId(request.getCurrentQueueId());
        room.setStatus(ExaminationRoom.RoomStatus.valueOf(request.getStatus()));
        if (request.getIsActive() != null) {
            room.setIsActive(request.getIsActive());
        }

        if (request.getDoctorId() != null) {
            User doctor = userRepository.findById(request.getDoctorId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy bác sĩ với ID: " + request.getDoctorId()));
            
            List<ExaminationRoom> existingRooms = roomRepository.findActiveRoomsByDoctorIdExcludingRoom(
                    doctor.getUserId(), roomId);
            if (!existingRooms.isEmpty()) {
                for (ExaminationRoom oldRoom : existingRooms) {
                    oldRoom.setDoctor(null);
                    roomRepository.save(oldRoom);
                }
            }
            
            room.setDoctor(doctor);
        } else {
            room.setDoctor(null);
        }

        room = roomRepository.save(room);
        return toResponse(room);
    }

    public void deleteRoom(UUID roomId) {
        if (!roomRepository.existsById(roomId)) {
            throw new RuntimeException("Không tìm thấy phòng khám với ID: " + roomId);
        }
        roomRepository.deleteById(roomId);
    }

    public List<DoctorSimpleResponse> getAllDoctors() {
        List<UserRole> doctorUserRoles = userRoleRepository.findByRoleName("bac_si");
        List<User> allDoctors = doctorUserRoles.stream()
                .map(UserRole::getUser)
                .filter(user -> user.getIsVerified() != null && user.getIsVerified())
                .collect(Collectors.toList());
        
        List<ExaminationRoom> activeRoomsWithDoctors = roomRepository.findByIsActiveTrue().stream()
                .filter(room -> room.getDoctor() != null)
                .collect(Collectors.toList());
        
        java.util.Set<UUID> doctorsWithRooms = activeRoomsWithDoctors.stream()
                .map(room -> room.getDoctor().getUserId())
                .collect(Collectors.toSet());
        
        return allDoctors.stream()
                .filter(doctor -> !doctorsWithRooms.contains(doctor.getUserId()))
                .map(user -> DoctorSimpleResponse.builder()
                        .doctorId(user.getUserId())
                        .fullName(user.getFullName())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .build())
                .collect(Collectors.toList());
    }

    public List<DoctorSimpleResponse> getAvailableDoctorsForUpdate(UUID currentRoomId) {
        List<DoctorSimpleResponse> availableDoctors = getAllDoctors();
        
        if (currentRoomId != null) {
            ExaminationRoom currentRoom = roomRepository.findById(currentRoomId).orElse(null);
            if (currentRoom != null && currentRoom.getDoctor() != null) {
                User currentDoctor = currentRoom.getDoctor();
                boolean alreadyInList = availableDoctors.stream()
                        .anyMatch(d -> d.getDoctorId().equals(currentDoctor.getUserId()));
                
                if (!alreadyInList) {
                    DoctorSimpleResponse currentDoctorResponse = DoctorSimpleResponse.builder()
                            .doctorId(currentDoctor.getUserId())
                            .fullName(currentDoctor.getFullName())
                            .email(currentDoctor.getEmail())
                            .phone(currentDoctor.getPhone())
                            .build();
                    availableDoctors.add(currentDoctorResponse);
                }
            }
        }
        
        return availableDoctors;
    }

    public List<ExaminationRoomResponse> getRoomsByDoctor(UUID doctorId) {
        return roomRepository.findByDoctorUserId(doctorId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public Map<String, Long> getRoomCountByDoctor() {
        List<ExaminationRoom> allRooms = roomRepository.findAll();
        return allRooms.stream()
                .filter(room -> room.getDoctor() != null && room.getIsActive() != null && room.getIsActive())
                .collect(Collectors.groupingBy(
                        room -> room.getDoctor().getFullName(),
                        Collectors.counting()
                ));
    }

    /**
     * Phân bệnh nhân vào phòng (Task 2.4 — hành vi chuẩn):
     * chỉ gán phòng cho queue, queue GIỮ nguyên Waiting, phòng KHÔNG chuyển Occupied.
     * Bệnh nhân chỉ chuyển "Đang khám" khi bác sĩ bấm "Gọi bệnh nhân kế tiếp".
     */
    @Transactional
    public ExaminationRoomResponse assignPatientToRoom(AssignRoomRequest request) {
        ExaminationRoom room = roomRepository.findById(request.getRoomId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám với ID: " + request.getRoomId()));

        if (!room.getIsActive()) {
            throw new RuntimeException("Phòng khám đang không hoạt động");
        }

        if (room.getDoctor() == null) {
            throw new RuntimeException("Phòng khám chưa được gán bác sĩ, vui lòng gán bác sĩ trước khi phân bệnh nhân");
        }

        if (room.getStatus() == ExaminationRoom.RoomStatus.Occupied) {
            throw new RuntimeException("Phòng khám đang bận, vui lòng chọn phòng khác");
        }

        Queue queue = queueRepository.findById(request.getQueueId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bệnh nhân trong hàng đợi với ID: " + request.getQueueId()));

        if (queue.getStatus() != Queue.QueueStatus.Waiting) {
            throw new RuntimeException("Bệnh nhân không ở trạng thái chờ khám (status: " + queue.getStatus() + ")");
        }

        // CHỈ gán phòng — tuyệt đối không tự chuyển InProgress (Task 2.4)
        queue.setAssignedRoom(room);
        queueRepository.save(queue);

        return toResponse(room);
    }

    // =====================================================================================
    // PHẦN GỘP TỪ RoomService (Task 2.4 — hợp nhất nguồn xử lý phòng duy nhất)
    // =====================================================================================

    /** Danh sách phòng đang hoạt động (cho lễ tân) */
    public List<RoomResponse> getAllActiveRooms() {
        return roomRepository.findByIsActiveTrueOrderByRoomNameAsc().stream()
                .map(this::mapToRoomResponse)
                .toList();
    }

    /** Danh sách phòng trống có bác sĩ trực */
    public List<RoomResponse> getAvailableRooms() {
        return roomRepository.findByIsActiveTrue().stream()
                .filter(r -> r.getDoctor() != null)
                .map(this::mapToRoomResponse)
                .toList();
    }

    /** Chi tiết phòng dạng RoomResponse (tên riêng để tránh trùng getRoomById) */
    public RoomResponse getRoomDetail(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));
        return mapToRoomResponse(room);
    }

    /**
     * Gọi bệnh nhân kế tiếp trong phòng: hoàn tất người đang khám,
     * chuyển người kế tiếp sang InProgress và khóa phòng (Occupied).
     */
    @Transactional
    public ApiResponse<QueuePatientResponse> callNextPatient(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));

        if (!room.getIsActive() || room.getDoctor() == null) {
            return ApiResponse.error("Phòng khám không hoạt động hoặc chưa có bác sĩ");
        }

        List<Queue> waiting = queueRepository.findWaitingQueuesByRoomIdOrderedByPriority(roomId);

        if (waiting.isEmpty()) {
            return ApiResponse.error("Không còn bệnh nhân nào chờ trong phòng");
        }

        Queue next = waiting.get(0);

        // Hoàn tất người đang khám (nếu có)
        if (room.getCurrentQueueId() != null) {
            queueRepository.findById(room.getCurrentQueueId())
                    .ifPresent(current -> {
                        current.setStatus(Queue.QueueStatus.Completed);
                        current.setEndTime(LocalDateTime.now());
                        queueRepository.save(current);
                    });
        }

        // Gọi bệnh nhân mới
        next.setStatus(Queue.QueueStatus.InProgress);
        next.setStartTime(LocalDateTime.now());
        queueRepository.save(next);

        room.setCurrentQueueId(next.getQueueId());
        room.setStatus(ExaminationRoom.RoomStatus.Occupied);
        roomRepository.save(room);

        return ApiResponse.success("Đã gọi bệnh nhân: " + next.getQueueNumber(), queueService.mapToDto(next));
    }

    /** Hoàn tất ca khám hiện tại — giải phóng phòng */
    @Transactional
    public ApiResponse<RoomResponse> completeExamination(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));

        if (room.getCurrentQueueId() == null) {
            return ApiResponse.error("Phòng không có bệnh nhân đang khám");
        }

        Queue current = queueRepository.findById(room.getCurrentQueueId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bệnh nhân"));

        current.setStatus(Queue.QueueStatus.Completed);
        current.setEndTime(LocalDateTime.now());
        queueRepository.save(current);

        room.setCurrentQueueId(null);
        room.setStatus(ExaminationRoom.RoomStatus.Available);
        roomRepository.save(room);

        return ApiResponse.success("Hoàn tất khám", mapToRoomResponse(room));
    }

    /** Hủy phân phòng — đưa bệnh nhân về hàng chờ, giải phóng phòng */
    @Transactional
    public ApiResponse<RoomResponse> cancelRoomAssignment(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));

        if (room.getCurrentQueueId() == null) {
            return ApiResponse.error("Phòng không có bệnh nhân nào");
        }

        Queue queue = queueRepository.findById(room.getCurrentQueueId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thông tin khám"));

        queue.setAssignedRoom(null);
        queue.setStatus(Queue.QueueStatus.Waiting);
        queue.setStartTime(null);
        queueRepository.save(queue);

        room.setCurrentQueueId(null);
        room.setStatus(ExaminationRoom.RoomStatus.Available);
        roomRepository.save(room);

        return ApiResponse.success("Đã hủy phân phòng", mapToRoomResponse(room));
    }

    /** Bệnh nhân đang được khám trong phòng (null nếu không có) */
    public QueuePatientResponse getCurrentPatientInRoom(UUID roomId) {
        ExaminationRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phòng khám"));

        if (room.getCurrentQueueId() == null) return null;

        return queueRepository.findById(room.getCurrentQueueId())
                .map(queueService::mapToDto)
                .orElse(null);
    }

    /** Lịch sử khám đã hoàn tất trong phòng */
    public List<QueuePatientResponse> getRoomHistory(UUID roomId) {
        return queueRepository.findByAssignedRoomRoomId(roomId)
                .stream()
                .filter(q -> q.getStatus() == Queue.QueueStatus.Completed)
                .map(queueService::mapToDto)
                .toList();
    }

    /** Thống kê tổng quan phòng khám */
    public RoomStatistics getRoomStatistics() {
        List<ExaminationRoom> allRooms = roomRepository.findByIsActiveTrue();
        long available = allRooms.stream()
                .filter(r -> r.getStatus() == ExaminationRoom.RoomStatus.Available)
                .count();
        long occupied = allRooms.size() - available;

        return RoomStatistics.builder()
                .totalRooms((int) allRooms.size())
                .availableRooms((int) available)
                .occupiedRooms((int) occupied)
                .build();
    }

    private RoomResponse mapToRoomResponse(ExaminationRoom room) {
        RoomResponse res = new RoomResponse();
        res.setRoomId(room.getRoomId());
        res.setRoomName(room.getRoomName());
        res.setStatus(room.getStatus().name());
        res.setIsActive(room.getIsActive());
        res.setCurrentQueueId(room.getCurrentQueueId());

        if (room.getDoctor() != null) {
            res.setDoctorId(room.getDoctor().getUserId());
            res.setDoctorName(room.getDoctor().getFullName());
        }
        return res;
    }

    /** Thống kê phòng khám (chuyển từ RoomService) */
    @lombok.Data
    @lombok.Builder
    public static class RoomStatistics {
        private int totalRooms;
        private int availableRooms;
        private int occupiedRooms;
    }

    private ExaminationRoomResponse toResponse(ExaminationRoom room) {
        return ExaminationRoomResponse.builder()
                .roomId(room.getRoomId())
                .roomName(room.getRoomName())
                .doctorId(room.getDoctor() != null ? room.getDoctor().getUserId() : null)
                .doctorName(room.getDoctor() != null ? room.getDoctor().getFullName() : null)
                .currentQueueId(room.getCurrentQueueId())
                .status(room.getStatus().name())
                .isActive(room.getIsActive())
                .build();
    }
}

