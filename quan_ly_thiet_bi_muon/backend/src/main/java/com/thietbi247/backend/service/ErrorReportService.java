package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.ErrorReportRequest;
import com.thietbi247.backend.dto.responsitory.AdminErrorReportResponse;
import com.thietbi247.backend.dto.responsitory.ErrorReportResponse;
import com.thietbi247.backend.entity.*;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.ErrorReportMapper;
import com.thietbi247.backend.repository.*;
import com.thietbi247.backend.util.HtmlSanitizerUtil;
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
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ErrorReportService {
    ErrorReportMapper mapper;
    ErrorReportRepository repository;
    CurrentUser currentUser;
    BorrowAccess borrowAccess;
    ApprovalRepository approvalRepository;
    HistoryRepository historyRepository;

    @PreAuthorize("hasRole('EMPLOYEE')")
    public ErrorReportResponse createErrorReport(ErrorReportRequest request) {
        User user = currentUser.require();

        RequestBorrow requestBorrow = borrowAccess.requireActive(request.getRequestBorrow_id(), user);
        if (requestBorrow.getErrorReport() != null) {
            throw new AppException(ErrorCode.REQUEST_STATE_CONFLICT);
        }

        LocalDateTime now = LocalDateTime.now();
        Device device = requestBorrow.getDevice();
        requestBorrow.setErrorDate(now);
        requestBorrow.getHistory().setErrorDate(now);

        // [BEFORE - CODE CŨ]: ErrorReport errorReport = mapper.toErrorReport(request); (lưu thẳng request.getDescription() chứa <script>/<img onerror> xuống DB)
        // [AFTER - ĐÃ FIX]: Làm sạch mã độc & từ chối HTTP 400 nếu chuỗi rỗng sau khi loại bỏ XSS
        ErrorReport errorReport = mapper.toErrorReport(request);
        errorReport.setDescription(HtmlSanitizerUtil.sanitizeRequiredPlainText(request.getDescription()));
        errorReport.setRequestBorrow(requestBorrow);
        errorReport.setUser(user);
        errorReport.setErrorDate(now);
        errorReport = repository.save(errorReport);
        requestBorrow.setErrorReport(errorReport);

        Approval approval = Approval.builder()
                .status(ApprovalStatus.PENDING)
                .requestDate(now)
                .user(user)
                .type(ApprovalType.ERROR_REPORT)
                .errorReport(errorReport)
                .device(device)
                .build();
        approval = approvalRepository.save(approval);

        History history = History.builder()
                .borrowDate(requestBorrow.getBorrowDate())
                .errorDate(now)
                .user(user)
                .device(device)
                .errorReport(errorReport)
                .approval(approval)
                .build();
        historyRepository.save(history);

        return mapper.toErrorReportResponse(errorReport);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<ErrorReportResponse> getAllErrorReport() {
        List<ErrorReport>  errorReports = repository.findAll();
        return errorReports.stream()
                .map(mapper::toErrorReportResponse)
                .sorted(Comparator.comparing(ErrorReportResponse::getErrorDate).reversed())
                .collect(Collectors.toList());
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAll() {
        List<Approval> approvals = approvalRepository.findAllByType(ApprovalType.ERROR_REPORT);

        boolean hasNonPending = approvals.stream()
                .anyMatch(a -> a.getStatus() != ApprovalStatus.PENDING);
        if (hasNonPending) {
            throw new AppException(ErrorCode.CANNOT_DELETE_APPROVED_OR_REJECTED);
        }

        List<ErrorReport> reports = repository.findAll();

        List<History> histories = historyRepository.findAllByApprovalIn(approvals);
        historyRepository.deleteAll(histories);

        repository.saveAll(reports);
        approvalRepository.deleteAll(approvals);
        repository.deleteAll(reports);
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<ErrorReportResponse> getInfo() {
        User user = currentUser.require();

        List<ErrorReport> errorReports = repository.findAllByUser(user);
        return errorReports.stream().map(mapper::toErrorReportResponse)
                .sorted(Comparator.comparing(ErrorReportResponse::getErrorDate).reversed())
                .collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<AdminErrorReportResponse> getErrorReportApproved() {
        List<ErrorReport> report = repository.findAllApprovedErrorReports();
        return report.stream().map(mapper::toAdminErrorReportResponse)
                .sorted(Comparator.comparing(AdminErrorReportResponse::getErrorDate).reversed())
                .collect(Collectors.toList());
    }

}
