package com.thietbi247.backend.controller;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.security.SafePathService;
import com.thietbi247.backend.service.CloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageUploadController {

    private final CloudinaryService cloudinaryService;
    private final SafePathService safePathService;

    /* [BEFORE - CODE CŨ (commit d5f4886)]:
     * Không khóa @PreAuthorize("hasRole('ADMIN')"), không chuẩn hóa đường dẫn Path.normalize(),
     * không kiểm tra phần mở rộng / MIME / magic bytes (gửi ../../etc/passwd.jsp vẫn đẩy lên Cloudinary
     * trả HTTP 200), và trả thẳng e.getMessage() ra HTTP 500 làm lộ lỗi nội bộ.
     *
     * @PostMapping("/upload")
     * public ResponseEntity<?> uploadImage(@RequestParam("file") MultipartFile file) {
     *     try {
     *         String imageUrl = cloudinaryService.uploadFile(file);
     *         return ResponseEntity.ok(imageUrl);
     *     } catch (Exception e) {
     *         return ResponseEntity.status(500).body("Upload failed: " + e.getMessage());
     *     }
     * }
     */
    // [AFTER - ĐÃ FIX (Issue #5)]: Khóa quyền ADMIN, kiểm duyệt tệp qua SafePathService và ẩn lỗi nội bộ
    @PostMapping("/upload")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> uploadImage(@RequestParam("file") MultipartFile file) {
        safePathService.validateUploadedImage(file);
        try {
            String imageUrl = cloudinaryService.uploadFile(file);
            return ResponseEntity.ok(imageUrl);
        } catch (IOException e) {
            throw new AppException(ErrorCode.FILE_UPLOAD_FAILED);
        }
    }
}
