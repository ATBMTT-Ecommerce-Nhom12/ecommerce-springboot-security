package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.dto.request.ReturnDeviceRequest;
import com.thietbi247.backend.dto.responsitory.ReturnDeviceResponse;
import com.thietbi247.backend.entity.Approval;
import com.thietbi247.backend.entity.History;
import com.thietbi247.backend.entity.ReturnDevice;
import com.thietbi247.backend.mapper.ReturnDeviceMapper;
import com.thietbi247.backend.repository.ApprovalRepository;
import com.thietbi247.backend.repository.HistoryRepository;
import com.thietbi247.backend.repository.ReturnDeviceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class ReturnDeviceService {
    private final ReturnDeviceRepository returnDeviceRepository;
    private final ApprovalRepository approvalRepository;
    private final HistoryRepository historyRepository;
    private final CurrentUser currentUser;
    private final BorrowAccess borrowAccess;
    private final ReturnDeviceMapper mapper;

    @PreAuthorize("hasRole('EMPLOYEE')")
    public ReturnDeviceResponse createReturnDevice(ReturnDeviceRequest request) {
        var user = currentUser.require();
        var borrow = borrowAccess.requireActive(request.getRequestBorrow_id(), user);
        var device = borrow.getDevice();
        var now = LocalDateTime.now();

        var returned = mapper.toReturnDevice(request);
        returned.setUser(user);
        returned.setDevice(device);
        returned.setRequestBorrow(borrow);
        returned.setReturnDate(now);
        returnDeviceRepository.save(returned);
        borrow.setReturnDevice(returned);
        borrow.getHistory().setReturnDate(now);

        Approval approval = approvalRepository.save(Approval.builder()
                .status(ApprovalStatus.PENDING)
                .requestDate(now)
                .returnDevice(returned)
                .type(ApprovalType.RETURN_DEVICE)
                .user(user)
                .device(device)
                .build());

        historyRepository.save(History.builder()
                .returnDate(now)
                .borrowDate(borrow.getBorrowDate())
                .user(user)
                .returnDevice(returned)
                .approval(approval)
                .device(device)
                .build());

        return mapper.toReturnDeviceResponse(returned);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<ReturnDeviceResponse> getAllReturnDevice() {
        return responses(returnDeviceRepository.findAll());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAll() {
        var approvals = approvalRepository.findAllByType(ApprovalType.RETURN_DEVICE);
        historyRepository.deleteAll(historyRepository.findAllByApprovalIn(approvals));
        approvalRepository.deleteAll(approvals);
        returnDeviceRepository.deleteAll();
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<ReturnDeviceResponse> getInfo() {
        return responses(returnDeviceRepository.findAllByUser(currentUser.require()));
    }

    private List<ReturnDeviceResponse> responses(List<ReturnDevice> returns) {
        return returns.stream().map(mapper::toReturnDeviceResponse)
                .sorted(Comparator.comparing(ReturnDeviceResponse::getReturnDate).reversed())
                .toList();
    }
}
