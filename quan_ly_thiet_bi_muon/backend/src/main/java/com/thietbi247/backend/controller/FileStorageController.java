package com.thietbi247.backend.controller;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.security.SafePathService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Controlled local file download endpoint backed by {@link SafePathService}
 * (Path.normalize() + root-directory containment verification).
 */
@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileStorageController {

    private final SafePathService safePathService;

    @GetMapping("/download")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE', 'TECHNICIAN')")
    public ResponseEntity<Resource> downloadFile(@RequestParam("name") String fileName) {
        Path safePath = safePathService.resolveSafePath(fileName);

        if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }

        try {
            Resource resource = new UrlResource(safePath.toUri());
            String contentType = Files.probeContentType(safePath);
            MediaType mediaType = contentType != null
                    ? MediaType.parseMediaType(contentType)
                    : MediaType.APPLICATION_OCTET_STREAM;

            HttpHeaders headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.attachment()
                    .filename(safePath.getFileName().toString(), StandardCharsets.UTF_8)
                    .build());
            headers.add("X-Content-Type-Options", "nosniff");

            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .headers(headers)
                    .body(resource);
        } catch (IOException ex) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
    }
}
