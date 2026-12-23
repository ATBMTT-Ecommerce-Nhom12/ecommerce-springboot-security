package com.thietbi247.backend.exception;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import com.thietbi247.backend.security.SecurityAuditLogger;
import com.thietbi247.backend.security.SecurityAuditLogger.SecurityEventType;
import com.thietbi247.backend.security.SecurityAuditLogger.Severity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.time.LocalDateTime;

@ControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final SecurityAuditLogger securityAuditLogger;

    /* [BEFORE - CODE CŨ (commit d5f4886)]:
     * Luôn trả ResponseEntity.badRequest() (HTTP 400) cho cả AppException lẫn AuthorizationDeniedException
     * (thay vì HTTP 403 Forbidden), và hoàn toàn KHÔNG ghi nhật ký bảo mật khi bị từ chối quyền hoặc lỗi validation.
     *
     * @ExceptionHandler(value = AuthorizationDeniedException.class)
     * ResponseEntity<ApiResponse> handleAuthorizationDeniedException(AuthorizationDeniedException exception) {
     *     ErrorCode error = ErrorCode.UNAUTHORIZED;
     *     ...
     *     return ResponseEntity.badRequest().body(apiResponse); // Sai mã 400 thay vì 403, 0 dòng log
     * }
     */
    // [AFTER - ĐÃ FIX (Issue #5)]: Trả đúng HTTP status (403/401/400/404) và ghi log ACCESS_DENIED / VALIDATION_FAILURE
    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse<?>> handleAppException(AppException exception) {
        ErrorCode error = exception.getError();
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(error.getCode())
                .message(error.getMessage())
                .status(error.getStatus())
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.status(error.getStatus()).body(apiResponse);
    }

    @ExceptionHandler(value = {AuthorizationDeniedException.class, AccessDeniedException.class})
    ResponseEntity<ApiResponse<?>> handleAuthorizationDeniedException(Exception exception) {
        securityAuditLogger.logCurrentRequest(
                SecurityEventType.ACCESS_DENIED,
                Severity.HIGH,
                "Method security denied access: " + exception.getMessage()
        );

        ErrorCode error = ErrorCode.UNAUTHORIZED;
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(error.getCode())
                .message(error.getMessage())
                .status(error.getStatus())
                .timestamp(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(apiResponse);
    }

    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<?>> handleMethodArgumentNotValidException(MethodArgumentNotValidException exception) {
        FieldError fieldError = exception.getBindingResult().getFieldError();
        String errorKey = fieldError != null ? fieldError.getDefaultMessage() : null;
        String fieldName = fieldError != null ? fieldError.getField() : "unknown";

        securityAuditLogger.logCurrentRequest(
                SecurityEventType.VALIDATION_FAILURE,
                Severity.MEDIUM,
                "Input validation rejected field=" + fieldName + " rule=" + errorKey
        );

        ErrorCode errorCode;
        try {
            errorCode = errorKey != null ? ErrorCode.valueOf(errorKey) : ErrorCode.INVALID_REQUEST;
        } catch (IllegalArgumentException e) {
            errorCode = ErrorCode.INVALID_REQUEST;
        }
        ApiResponse<?> response = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .status(errorCode.getStatus())
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.badRequest().body(response);
    }
}
