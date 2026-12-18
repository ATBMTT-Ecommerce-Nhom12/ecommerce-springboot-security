package com.thietbi247.backend.exception;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.time.LocalDateTime;

@Slf4j
@Builder
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse> handleAppException(AppException exception) {
        ErrorCode error = exception.getError();
        ApiResponse apiResponse = ApiResponse.builder()
                .code(error.getCode())
                .message(error.getMessage())
                .status(error.getStatus())
                .timestamp(LocalDateTime.now())
                .build();

        // [BEFORE - CODE CŨ]: return ResponseEntity.badRequest().body(apiResponse); (luôn trả HTTP 400 thay vì đúng HttpStatus của ErrorCode)
        return ResponseEntity.status(error.getStatus()).body(apiResponse);
    }

    @ExceptionHandler(value = AuthorizationDeniedException.class)
    ResponseEntity<ApiResponse> handleAuthorizationDeniedException(AuthorizationDeniedException exception) {
        ErrorCode error = ErrorCode.UNAUTHORIZED;
        ApiResponse apiResponse = ApiResponse.builder()
                .code(error.getCode())
                .message(error.getMessage())
                .status(error.getStatus())
                .timestamp(LocalDateTime.now())
                .build();
        // [BEFORE - CODE CŨ]: return ResponseEntity.badRequest().body(apiResponse);
        return ResponseEntity.status(error.getStatus()).body(apiResponse);
    }

    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse> handleMethodArgumentNotValidException(MethodArgumentNotValidException exception) {
        ErrorCode errorCode = ErrorCode.INVALID_REQUEST;
        if (exception.getBindingResult().getFieldError() != null) {
            String errorKey = exception.getBindingResult().getFieldError().getDefaultMessage();
            if (errorKey != null) {
                try {
                    errorCode = ErrorCode.valueOf(errorKey);
                } catch (IllegalArgumentException ignored) {
                    errorCode = ErrorCode.INVALID_REQUEST;
                }
            }
        }
        ApiResponse response = ApiResponse.builder()
                .code(errorCode.getCode())
                .message(errorCode.getMessage())
                .status(errorCode.getStatus())
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.badRequest().body(response);
    }

    // [BEFORE - CODE CŨ]: Chưa có handler tổng quát cho Exception -> có thể trả 500 mặc định kèm chi tiết/stacktrace
    // [AFTER - ĐÃ FIX]: Bắt mọi Exception bất ngờ, chỉ ghi log ở server và trả thông báo chung ra client
    /**
     * Prevents leaking stack traces, SQL exceptions, or internal implementation details (CWE-200 / CWE-209).
     */
    @ExceptionHandler(value = Exception.class)
    ResponseEntity<ApiResponse> handleUnexpectedException(Exception exception) {
        log.error("Unhandled internal error", exception);
        ErrorCode error = ErrorCode.UNCATEGORIZED_EXCEPTION;
        ApiResponse response = ApiResponse.builder()
                .code(error.getCode())
                .message("Internal server error")
                .status(error.getStatus())
                .timestamp(LocalDateTime.now())
                .build();
        return ResponseEntity.status(error.getStatus()).body(response);
    }
}
