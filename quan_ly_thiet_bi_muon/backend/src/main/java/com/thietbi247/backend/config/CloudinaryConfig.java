package com.thietbi247.backend.config;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CloudinaryConfig {

    @Bean
    public Cloudinary cloudinary() {
        return new Cloudinary(ObjectUtils.asMap(
        		"cloud_name", "de7bzkcd1",
                "api_key", "119976584947468",
                "api_secret", "D6nKNBs-AsQU_Cv6qUr4IPdZHt8",
                "secure", true
        ));
    }
}