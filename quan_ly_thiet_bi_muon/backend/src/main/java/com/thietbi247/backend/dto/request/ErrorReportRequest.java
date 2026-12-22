package com.thietbi247.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ErrorReportRequest {
    @NotBlank(message = "INVALID_REQUEST")
    @Size(max = 1000, message = "INVALID_REQUEST")
    String description;

    @NotBlank(message = "INVALID_REQUEST")
    String requestBorrow_id;
}
