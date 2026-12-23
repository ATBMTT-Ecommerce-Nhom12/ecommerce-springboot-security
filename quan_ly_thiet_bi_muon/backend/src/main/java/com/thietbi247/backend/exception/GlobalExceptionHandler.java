package com.thietbi247.backend.exception;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import com.thietbi247.backend.util.ApiResponseUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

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

    // Chuẩn hóa lỗi validation DTO thành HTTP 400 kèm danh sách fieldErrors
    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Map<String, String>>> handleMethodArgumentNotValidException(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ErrorCode matchedErrorCode = null;

        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            String rawMessage = fieldError.getDefaultMessage();
            String resolvedMessage = rawMessage;
            if (rawMessage != null) {
                try {
                    ErrorCode code = ErrorCode.valueOf(rawMessage);
                    resolvedMessage = code.getMessage();
                    if (matchedErrorCode == null) {
                        matchedErrorCode = code;
                    }
                } catch (IllegalArgumentException ignored) {
                    // Giữ nguyên thông báo validation chi tiết từ annotation
                }
            }
            fieldErrors.put(fieldError.getField(), resolvedMessage);
        }

        int code = (matchedErrorCode != null && fieldErrors.size() == 1)
                ? matchedErrorCode.getCode()
                : ErrorCode.INVALID_REQUEST.getCode();
        String message = fieldErrors.isEmpty()
                ? ErrorCode.INVALID_REQUEST.getMessage()
                : String.join("; ", fieldErrors.values());

        ApiResponse<Map<String, String>> response = ApiResponse.<Map<String, String>>builder()
                .code(code)
                .message(message)
                .status(HttpStatus.BAD_REQUEST)
                .data(fieldErrors)
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.badRequest().body(response);
    }

    // Chuẩn hóa lỗi tham số không hợp lệ từ tầng service thành HTTP 400
    @ExceptionHandler(value = IllegalArgumentException.class)
    ResponseEntity<ApiResponse<Void>> handleIllegalArgumentException(IllegalArgumentException exception) {
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message(exception.getMessage())
                .status(HttpStatus.BAD_REQUEST)
                .timestamp(LocalDateTime.now())
                .build();
        return ResponseEntity.badRequest().body(response);
    }

    // Bắt lỗi parse JSON / Type Confusion / sai định dạng dueDate và trả về 400 Bad Request, không lộ stack trace
    @ExceptionHandler(value = HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadableException(HttpMessageNotReadableException exception) {
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .code(ErrorCode.INVALID_REQUEST.getCode())
                .message("Dữ liệu JSON không hợp lệ hoặc sai kiểu/định dạng (ví dụ dueDate phải theo chuẩn yyyy-MM-dd'T'HH:mm)")
                .status(HttpStatus.BAD_REQUEST)
                .timestamp(LocalDateTime.now())
                .build();
        return ResponseEntity.badRequest().body(response);
    }
}
