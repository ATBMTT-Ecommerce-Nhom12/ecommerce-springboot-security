package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.RequestBorowRequest;
import com.thietbi247.backend.dto.responsitory.RequestBorrowResponse;
import com.thietbi247.backend.entity.*;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.RequestBorrowMapper;
import com.thietbi247.backend.repository.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RequestBorrowService {

    RequestBorrowMapper mapper;
    RequestBorrowRepository repository;
    ApprovalRepository approvalRepository;
    CurrentUser currentUser;
    BorrowAccess borrowAccess;
    HistoryRepository historyRepository;
    DeviceRepository deviceRepository;

    private static final Pattern ZERO_WIDTH_AND_CONTROL_PATTERN = Pattern.compile("[\\u200B-\\u200D\\uFEFF\\p{Cntrl}]");
    private static final Pattern DANGEROUS_REASON_PATTERN = Pattern.compile("(?i)(<\\s*/?\\s*script|javascript:|onerror\\s*=|onload\\s*=)");

    @PreAuthorize("hasRole('EMPLOYEE')")
    public RequestBorrowResponse createRequestBorrow(RequestBorowRequest request) {
        // Lấy user hiện tại
        User user = currentUser.require();

        // [CODE CU - BEFORE FIX Task #2]
        // // Kiểm tra device_id
        // if (request.getDevice_id() == null || request.getDevice_id().isEmpty()) {
        //     throw new AppException(ErrorCode.DEVICE_NOT_EXISTS);
        // }
        //
        // // Lấy device
        // Device device = deviceRepository.findById(request.getDevice_id())
        //         .orElseThrow(() -> new AppException(ErrorCode.DEVICE_NOT_EXISTS));
        //
        // // Tạo RequestBorrow
        // RequestBorrow borrow = RequestBorrow.builder()
        //         .user(user)
        //         .borrowDate(LocalDateTime.now())
        //         .borrowReason(request.getBorrowReason())
        //         .dueDate(request.getDueDate())
        //         .device(device) // mỗi request chỉ 1 device
        //         .build();
        // [CODE CO BAN - BASIC FIX Task #2]
        // // Chuẩn hóa và kiểm tra device_id / borrowReason trước khi truy vấn
        // String normalizedDeviceId = request.getDevice_id() != null ? request.getDevice_id().trim() : "";
        // String normalizedReason = request.getBorrowReason() != null ? request.getBorrowReason().trim() : "";
        // if (normalizedDeviceId.isEmpty()) {
        //     throw new IllegalArgumentException("Mã thiết bị (device_id) không được để trống");
        // }
        // if (normalizedReason.isEmpty()) {
        //     throw new IllegalArgumentException("Lý do mượn không được để trống");
        // }
        // [CODE NANG CAO - ADVANCED FIX Task #2] Làm sạch ký tự zero-width/control và chặn chuỗi chỉ gồm chữ số hoặc chuỗi script nguy hiểm
        String normalizedDeviceId = request.getDevice_id() != null
                ? ZERO_WIDTH_AND_CONTROL_PATTERN.matcher(request.getDevice_id()).replaceAll("").trim()
                : "";
        String normalizedReason = request.getBorrowReason() != null
                ? ZERO_WIDTH_AND_CONTROL_PATTERN.matcher(request.getBorrowReason()).replaceAll("").trim()
                : "";
        if (normalizedDeviceId.isEmpty()) {
            throw new IllegalArgumentException("Mã thiết bị (device_id) không được để trống");
        }
        if (normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("Lý do mượn không được để trống hoặc chỉ chứa ký tự điều khiển/khoảng trắng");
        }
        if (normalizedReason.matches("^\\d+$")) {
            throw new IllegalArgumentException("Lý do mượn không được chỉ gồm chữ số");
        }
        if (DANGEROUS_REASON_PATTERN.matcher(normalizedReason).find()) {
            throw new IllegalArgumentException("Lý do mượn chứa nội dung không hợp lệ");
        }

        // Lấy device
        Device device = deviceRepository.findById(normalizedDeviceId)
                .orElseThrow(() -> new AppException(ErrorCode.DEVICE_NOT_EXISTS));

        LocalDateTime now = LocalDateTime.now();
        // Tạo RequestBorrow (user lấy từ JWT, không nhận id/status/role từ client)
        RequestBorrow borrow = RequestBorrow.builder()
                .user(user)
                .borrowDate(now)
                .borrowReason(normalizedReason)
                .dueDate(request.getDueDate())
                .device(device) // mỗi request chỉ 1 device
                .build();

        borrow = repository.save(borrow);

        // Tạo Approval
        Approval approval = Approval.builder()
                .status(ApprovalStatus.PENDING)
                .requestDate(now)
                .user(user)
                .type(ApprovalType.REQUEST_BORROW)
                .requestBorrow(borrow)
                .device(device)
                .build();
        approval = approvalRepository.save(approval);
        borrow.setApproval(approval);

        // Tạo History
        History history = History.builder()
                .borrowDate(now)
                .requestBorrow(borrow)
                .user(user)
                .device(device)
                .approval(approval)
                .build();
        borrow.setHistory(historyRepository.save(history));

        return mapper.toRequestBorrowResponse(borrow);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<RequestBorrowResponse> getAllRequestBorrow() {
        List<RequestBorrow> requestBorrows = repository.findAll();
        return requestBorrows.stream()
                .map(mapper::toRequestBorrowResponse)
                .sorted(Comparator.comparing(RequestBorrowResponse::getBorrowDate).reversed())
                .collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public void deleteRequestBorrow(String requestBorrowId) {
        RequestBorrow borrow = borrowAccess.requireOwned(requestBorrowId, currentUser.require());
        cancelPending(borrow);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAll() {
        List<Approval> pending = approvalRepository.findAllByTypeAndStatus(
                ApprovalType.REQUEST_BORROW, ApprovalStatus.PENDING);
        for (Approval approval : pending) {
            cancelPending(approval.getRequestBorrow());
        }
    }

    private void cancelPending(RequestBorrow borrow) {
        if (borrow == null || borrow.getApproval() == null
                || borrow.getApproval().getStatus() != ApprovalStatus.PENDING
                || borrow.getReturnDevice() != null || borrow.getErrorReport() != null) {
            throw new AppException(ErrorCode.REQUEST_STATE_CONFLICT);
        }
        // Both associations cascade to the borrow. Never purge unrelated or decided requests.
        if (borrow.getHistory() != null) {
            historyRepository.delete(borrow.getHistory());
        }
        approvalRepository.delete(borrow.getApproval());
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<RequestBorrowResponse> getInfo() {
        User user = currentUser.require();

        List<RequestBorrow> requestBorrows = repository.findAllByUser(user);

        return requestBorrows.stream()
                .map(mapper::toRequestBorrowResponse)
                .sorted(Comparator.comparing(RequestBorrowResponse::getBorrowDate).reversed())
                .collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<RequestBorrowResponse> getApprovedRequestBorrows() {
        User user = currentUser.require();

        List<RequestBorrow> borrows = repository.findBorrowedDevicesNotReturnedByUser(user);

        return borrows.stream()
                .map(mapper::toRequestBorrowResponse)
                .collect(Collectors.toList());

    }
}
