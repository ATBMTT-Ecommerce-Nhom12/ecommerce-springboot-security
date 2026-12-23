package com.thietbi247.backend.config;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CloudinaryConfig {

    // [BEFORE - Đã thay thế]: Khởi tạo Cloudinary chưa cấu hình timeout kết nối/upload, dễ gây treo thread khi mạng chậm.
    // @Bean
    // public Cloudinary cloudinary() {
    //     return new Cloudinary(ObjectUtils.asMap("cloud_name", ..., "api_key", ..., "api_secret", ..., "secure", true));
    // }
    // [AFTER - Task DoS] Bổ sung tham số timeout (ms) từ cấu hình để tránh nghẽn thread khi gọi Cloudinary
    @Bean
    public Cloudinary cloudinary(@Value("${cloudinary.timeout-ms:10000}") int timeoutMs) {
        return new Cloudinary(ObjectUtils.asMap(
        		"cloud_name", "de7bzkcd1",
                "api_key", "119976584947468",
                "api_secret", "D6nKNBs-AsQU_Cv6qUr4IPdZHt8",
                "secure", true,
                "timeout", timeoutMs
        ));
    }
}