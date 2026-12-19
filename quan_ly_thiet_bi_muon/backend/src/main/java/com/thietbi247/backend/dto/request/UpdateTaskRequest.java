package com.thietbi247.backend.dto.request;

import com.thietbi247.backend.constant.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpdateTaskRequest {
     @NotBlank
     String id;          // Task cần update
     @NotNull
     TaskStatus status;      // Trạng thái mới
     String note;            // Ghi chú chi tiết
}
