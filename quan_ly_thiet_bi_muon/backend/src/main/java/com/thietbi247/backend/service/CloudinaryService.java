package com.thietbi247.backend.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
@Slf4j
public class CloudinaryService {

    @Autowired
    private Cloudinary cloudinary;


    public String uploadFile(MultipartFile file) throws IOException {
        // Reject anything that is not a small, real image before the bytes leave the server.
        String name = fileSafety.requireImage(file);
        try {
            Map uploadResult = cloudinary.uploader().upload(file.getBytes(),
                    ObjectUtils.asMap("resource_type", "image"));
            Object url = uploadResult.get("secure_url");
            if (url == null) {
                throw new AppException(ErrorCode.FILE_STORAGE_FAILED);
            }
            return url.toString(); // link ảnh trả về
        } catch (AppException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // Log the sanitized name only, never the exception text, which may contain paths or secrets.
            log.error("Upload failed for file {}", name, e);
            throw new AppException(ErrorCode.FILE_STORAGE_FAILED);
        }
    }
}
