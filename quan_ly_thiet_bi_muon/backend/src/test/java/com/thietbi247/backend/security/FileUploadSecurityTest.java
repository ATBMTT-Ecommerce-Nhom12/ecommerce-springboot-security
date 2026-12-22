package com.thietbi247.backend.security;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression cases for file/resource handling. The production class under test stays real;
 * only the outbound Cloudinary client and the AI chat client are replaced.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FileUploadSecurityTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    @Autowired
    MockMvc mvc;

    @MockitoBean
    Cloudinary cloudinary;

    private Uploader uploader;

    @BeforeEach
    void setUp() throws Exception {
        uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(java.util.Map.of("secure_url",
                "https://res.cloudinary.com/demo/image.png"));
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void nonImageUploadIsRejected() throws Exception {
        mvc.perform(multipart("/api/images/upload")
                        .file(new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes())))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void oversizedImageIsRejected() throws Exception {
        mvc.perform(multipart("/api/images/upload")
                        .file(new MockMultipartFile("file", "big.png", "image/png", new byte[6 * 1024 * 1024])))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void traversalFileNameIsRejected() throws Exception {
        mvc.perform(multipart("/api/images/upload")
                        .file(new MockMultipartFile("file", "..\\..\\evil.png", "image/png", PNG)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void declaredImageWithNonImageBytesIsRejected() throws Exception {
        mvc.perform(multipart("/api/images/upload")
                        .file(new MockMultipartFile("file", "fake.png", "image/png", "<script>".getBytes())))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void uploadFailureDoesNotLeakInternalDetails() throws Exception {
        when(uploader.upload(any(byte[].class), anyMap()))
                .thenThrow(new IOException("cannot write /srv/secret/upload.tmp"));
        mvc.perform(multipart("/api/images/upload")
                        .file(new MockMultipartFile("file", "photo.png", "image/png", PNG)))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("/srv/secret"))));
    }

    @Test
    void chatRejectsNonImageFile() throws Exception {
        mvc.perform(multipart("/api/chat_AI")
                        .file(new MockMultipartFile("file", "script.html", "text/html", "<script>".getBytes()))
                        .param("message", "xin chao"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void chatRejectsUnknownContentType() throws Exception {
        mvc.perform(multipart("/api/chat_AI")
                        .file(new MockMultipartFile("file", "blob.bin", null, PNG))
                        .param("message", "xin chao"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
