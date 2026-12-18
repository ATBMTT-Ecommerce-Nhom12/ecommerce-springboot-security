package com.thietbi247.backend.exception;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import lombok.Builder;
import org.apache.tomcat.websocket.AuthenticationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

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

        return ResponseEntity.badRequest().body(apiResponse);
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
        return ResponseEntity.badRequest().body(apiResponse);
    }

    // [CODE CU - BEFORE FIX Task #2]
    // @ExceptionHandler(value = MethodArgumentNotValidException.class)
    // ResponseEntity<ApiResponse> handleMethodArgumentNotValidException(MethodArgumentNotValidException exception) {
    //     String errorKey = exception.getBindingResult().getFieldError().getDefaultMessage();
    //     ErrorCode errorCode;
    //     try {
    //         errorCode = ErrorCode.valueOf(errorKey);//Nếu message thì map sang enum
    //     } catch (IllegalArgumentException e) {
    //         errorCode = ErrorCode.INVALID_REQUEST;
    //     }
    //     ApiResponse response = ApiResponse.builder()
    //             .code(errorCode.getCode())
    //             .message(errorCode.getMessage())
    //             .status(errorCode.getStatus())
    //             .timestamp(LocalDateTime.now())
    //             .build();
    //
    //     return ResponseEntity.badRequest().body(response);
    // }
    // [CODE MOI - AFTER FIX Task #2]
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

    // [CODE MOI - AFTER FIX Task #2]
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

    // [CODE CO BAN - BASIC FIX Task #2]
    // (Chưa có handler riêng cho HttpMessageNotReadableException — lỗi parse JSON / Type Confusion / sai định dạng dueDate bị rơi vào lỗi mặc định)
    // [CODE NANG CAO - ADVANCED FIX Task #2] Bắt lỗi parse JSON / Type Confusion / sai định dạng dueDate và trả về 400 Bad Request thống nhất, không lộ stack trace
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
