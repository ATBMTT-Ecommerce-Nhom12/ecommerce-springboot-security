package com.thietbi247.backend.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.thietbi247.backend.validator.DueDateConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RequestBorowRequest {
    // [CODE CU - BEFORE FIX Task #2]
    // @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm:ss dd/MM/yyyy")
    // String borrowReason;
    //
    // @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm")
    // @DueDateConstraint(max = 14, message = "INVALID_DUE_DATE")
    // LocalDateTime dueDate;
    // String device_id;
    // [CODE CO BAN - BASIC FIX Task #2]
    // @NotBlank(message = "Lý do mượn không được để trống")
    // @Size(max = 255, message = "Lý do mượn không được vượt quá 255 ký tự")
    // String borrowReason;
    // [CODE NANG CAO - ADVANCED FIX Task #2] Bổ sung @Pattern chặn borrowReason chỉ toàn chữ số, vẫn giữ @NotBlank và @Size(max = 255)
    @NotBlank(message = "Lý do mượn không được để trống")
    @Size(max = 255, message = "Lý do mượn không được vượt quá 255 ký tự")
    @Pattern(regexp = "^(?![\\s\\d]+$).*", message = "Lý do mượn không được chỉ gồm chữ số")
    String borrowReason;

    @NotNull(message = "Hạn trả không được để trống")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm")
    @DueDateConstraint(max = 14, message = "INVALID_DUE_DATE")
    LocalDateTime dueDate;

    @NotBlank(message = "Mã thiết bị (device_id) không được để trống")
    String device_id;
}