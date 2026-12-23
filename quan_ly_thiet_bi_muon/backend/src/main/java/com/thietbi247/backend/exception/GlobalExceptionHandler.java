package com.thietbi247.backend.exception;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import com.thietbi247.backend.util.ApiResponseUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(AppException.class)
    ResponseEntity<ApiResponse<Void>> handleAppException(AppException exception) {
        return ApiResponseUtil.error(exception.getError());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> handleAccessDenied() {
        return ApiResponseUtil.error(ErrorCode.UNAUTHORIZED);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception) {
        var field = exception.getBindingResult().getFieldError();
        if (field != null && field.getDefaultMessage() != null) {
            try {
                return ApiResponseUtil.error(ErrorCode.valueOf(field.getDefaultMessage()));
            } catch (IllegalArgumentException ignored) {
                // A default validation message is not an application error code.
            }
        }
        return ApiResponseUtil.error(ErrorCode.INVALID_REQUEST);
    }
}
