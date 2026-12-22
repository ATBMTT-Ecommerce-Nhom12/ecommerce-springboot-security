package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ApprovalStatus;
import com.thietbi247.backend.constant.ApprovalType;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.entity.RequestBorrow;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.repository.ApprovalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
class BorrowAccess {
    private final ApprovalRepository approvals;

    // Acquire the same decision lock as the admin workflow before inspecting state or writing history.
    RequestBorrow requireOwned(String id, User owner) {
        if (!StringUtils.hasText(id)) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        var approval = approvals.findOwnedBorrowForUpdate(id, owner)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND));
        var borrow = approval.getRequestBorrow();
        var history = borrow.getHistory();
        if (approval.getType() != ApprovalType.REQUEST_BORROW
                || history == null || history.getUser() == null || history.getApproval() == null
                || !owner.getId().equals(history.getUser().getId())
                || !approval.getId().equals(history.getApproval().getId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return borrow;
    }

    RequestBorrow requireActive(String id, User owner) {
        var borrow = requireOwned(id, owner);
        if (borrow.getApproval().getStatus() != ApprovalStatus.APPROVED) {
            throw new AppException(ErrorCode.REQUEST_BORROW_NOT_APPROVED);
        }
        if (borrow.getReturnDevice() != null || borrow.getHistory().getReturnDate() != null) {
            throw new AppException(ErrorCode.REQUEST_STATE_CONFLICT);
        }
        return borrow;
    }
}
