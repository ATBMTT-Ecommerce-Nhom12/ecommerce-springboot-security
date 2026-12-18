package com.thietbi247.backend.dto.request;

import com.thietbi247.backend.constant.ApprovalStatus;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ApprovalUpdateRequest {
    private String id;
    private ApprovalStatus status;
    @Size(max = 500, message = "INVALID_REQUEST")
    private String reason;
}
