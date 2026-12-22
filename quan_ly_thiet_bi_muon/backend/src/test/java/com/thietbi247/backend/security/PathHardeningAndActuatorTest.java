package com.thietbi247.backend.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.service.CloudinaryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PathHardeningAndActuatorTest {

    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SafePathService safePathService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    private ListAppender<ILoggingEvent> securityAppender;

    @BeforeEach
    void setUp() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityAuditLogger.LOGGER_NAME);
        securityAppender = new ListAppender<>();
        securityAppender.start();
        securityLogger.addAppender(securityAppender);
    }

    @AfterEach
    void tearDown() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityAuditLogger.LOGGER_NAME);
        securityLogger.detachAppender(securityAppender);
    }

    @Test
    void safePathServiceNormalizesValidRelativePathsWithinAllowedRoot() {
        Path resolved = safePathService.resolveSafePath("reports/device-guide.txt");
        assertThat(resolved.startsWith(safePathService.getAllowedRootDir())).isTrue();
        assertThat(resolved.getFileName().toString()).isEqualTo("device-guide.txt");
    }

    @Test
    void safePathServiceRejectsPathTraversalAndAbsolutePaths() {
        String[] maliciousPaths = {
                "../application.yaml",
                "../../etc/passwd",
                "sub/../../secret.txt",
                "..\\windows\\win.ini",
                "%2e%2e/secret.txt",
                "/etc/passwd",
                "C:\\Windows\\win.ini",
                "valid.png\0.jsp",
                "   "
        };

        for (String payload : maliciousPaths) {
            assertThatThrownBy(() -> safePathService.resolveSafePath(payload))
                    .isInstanceOf(AppException.class);
        }

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=PATH_TRAVERSAL_ATTEMPT"));
    }

    @Test
    @WithMockUser(username = "emp1", roles = {"EMPLOYEE"})
    void fileDownloadAllowsSafeFileInRootAndBlocksTraversal() throws Exception {
        Path sampleFile = safePathService.getAllowedRootDir().resolve("guide.txt");
        Files.writeString(sampleFile, "Safe manual content", StandardCharsets.UTF_8);

        try {
            mockMvc.perform(get("/api/files/download").param("name", "guide.txt"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(content().string("Safe manual content"));

            mockMvc.perform(get("/api/files/download").param("name", "../../etc/passwd"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(1011));

            mockMvc.perform(get("/api/files/download").param("name", "does-not-exist.txt"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(1013));

            assertThat(securityAppender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .anyMatch(msg -> msg.contains("type=PATH_TRAVERSAL_ATTEMPT") && msg.contains("actor=emp1"));
        } finally {
            Files.deleteIfExists(sampleFile);
        }
    }

    @Test
    void fileDownloadRejectsAnonymousUserWith401() throws Exception {
        mockMvc.perform(get("/api/files/download").param("name", "guide.txt"))
                .andExpect(status().isUnauthorized());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=UNAUTHORIZED_ACCESS"));
    }

    @Test
    @WithMockUser(username = "emp1", roles = {"EMPLOYEE"})
    void imageUploadIsLockedToAdminRole() throws Exception {
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "device.png", "image/png", VALID_PNG_BYTES);

        mockMvc.perform(multipart("/api/images/upload").file(validPng))
                .andExpect(status().isForbidden());

        verify(cloudinaryService, never()).uploadFile(any());
        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=ACCESS_DENIED") && msg.contains("actor=emp1"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void imageUploadBlocksTraversalDisallowedExtensionAndFakeMagicBytes() throws Exception {
        MockMultipartFile traversalFile = new MockMultipartFile(
                "file", "../../etc/passwd.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/images/upload").file(traversalFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1011));

        MockMultipartFile jspFile = new MockMultipartFile(
                "file", "shell.jsp", "text/plain", "<% out.println(1); %>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/images/upload").file(jspFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1012));

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file", "spoofed.png", "image/png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/images/upload").file(spoofedPng))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1012));

        verify(cloudinaryService, never()).uploadFile(any());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=PATH_TRAVERSAL_ATTEMPT"));
        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=MALICIOUS_FILE_UPLOAD"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void imageUploadSucceedsForValidAdminImage() throws Exception {
        when(cloudinaryService.uploadFile(any())).thenReturn("https://res.cloudinary.com/demo/image/upload/device.png");
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "device.png", "image/png", VALID_PNG_BYTES);

        mockMvc.perform(multipart("/api/images/upload").file(validPng))
                .andExpect(status().isOk())
                .andExpect(content().string("https://res.cloudinary.com/demo/image/upload/device.png"));
    }

    @Test
    void anonymousCannotCallAdminWriteEndpointsOrSensitiveActuator() throws Exception {
        mockMvc.perform(post("/api/admin/category")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category_name\":\"UnauthorizedCat\",\"status\":true}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/admin/device")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"RogueDevice\",\"quantity\":1}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(content().string(not(containsString("components"))));

        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "emp1", roles = {"EMPLOYEE"})
    void employeeIsDeniedAdminAndActuatorEndpointsWith403() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/approval"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/category")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category_name\":\"EmpCat\",\"status\":true}"))
                .andExpect(status().isForbidden());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .filteredOn(msg -> msg.contains("type=ACCESS_DENIED") && msg.contains("actor=emp1"))
                .hasSizeGreaterThanOrEqualTo(5);
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanAccessAllowedActuatorWhileSensitiveEndpointsRemainDisabled() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // Sensitive endpoints excluded in application.yaml must not be exposed even to ADMIN
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/actuator/mappings"))
                .andExpect(status().isNotFound());
    }
}
