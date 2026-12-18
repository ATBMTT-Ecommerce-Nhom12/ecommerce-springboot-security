package com.thietbi247.backend.controller;


import com.thietbi247.backend.service.CloudinaryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/images")
public class ImageUploadController {

    @Autowired
    private CloudinaryService cloudinaryService;

    ///api/images/upload
    @PostMapping("/upload")
    public ResponseEntity<?> uploadImage(@RequestParam("file") MultipartFile file) {
        try {
            String imageUrl = cloudinaryService.uploadFile(file);
            return ResponseEntity.ok(imageUrl);
        } catch (Exception e) {
            // [BEFORE - CODE CŨ]: return ResponseEntity.status(500).body("Upload failed: " + e.getMessage()); (lộ thông tin lỗi nội bộ)
            // [AFTER - ĐÃ FIX]: Ẩn e.getMessage() tránh rò rỉ thông tin (CWE-200)
            return ResponseEntity.status(500).body("Upload failed");
        }
    }
}
