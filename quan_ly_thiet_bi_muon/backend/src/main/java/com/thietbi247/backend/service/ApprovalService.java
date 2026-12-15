package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.ApprovalUpdateRequest;
import com.thietbi247.backend.dto.responsitory.ApprovalResponse;
import com.thietbi247.backend.entity.Approval;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.ApprovalMapper;
import com.thietbi247.backend.mapper.NotificationMapper;
import com.thietbi247.backend.repository.ApprovalRepository;
import com.thietbi247.backend.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class ApprovalService {
    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final ApprovalRepository repository;
    private final ApprovalMapper mapper;

    public List<ApprovalResponse> getAll() {
        return responses(repository.findAll());
    }

    public List<ApprovalResponse> getApprovalType(ApprovalType type) {
        return responses(repository.findAllByType(type));
    }

    private List<ApprovalResponse> responses(List<Approval> approvals) {
        return approvals.stream().map(mapper::toApprovalResponse)
                .sorted(Comparator.comparing(ApprovalResponse::getRequestDate).reversed())
                .toList();
    }

    @Transactional
    public ApprovalResponse updateApproval(ApprovalUpdateRequest request) {
        if (!StringUtils.hasText(request.getId())
                || (request.getStatus() != ApprovalStatus.APPROVED && request.getStatus() != ApprovalStatus.REJECTED)) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        var approval = repository.findForUpdateById(request.getId())
                .orElseThrow(() -> new AppException(ErrorCode.APPROVAL_NOT_EXISTS));
        if (approval.getStatus() != ApprovalStatus.PENDING) {
            throw new AppException(ErrorCode.REQUEST_STATE_CONFLICT);
        }

        mapper.updateApproval(approval, request);
        notificationRepository.save(notificationMapper.fromApproval(approval));
        return mapper.toApprovalResponse(approval);
    }
}
