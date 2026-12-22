package com.thietbi247.backend.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityAuditLoggingTest {

    @Autowired
    private MockMvc mockMvc;

    private ListAppender<ILoggingEvent> securityAppender;

    @BeforeEach
    void attachAppender() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityAuditLogger.LOGGER_NAME);
        securityAppender = new ListAppender<>();
        securityAppender.start();
        securityLogger.addAppender(securityAppender);
    }

    @AfterEach
    void detachAppender() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityAuditLogger.LOGGER_NAME);
        securityLogger.detachAppender(securityAppender);
    }

    @Test
    void failedLoginLogsEventWithoutLeakingPassword() throws Exception {
        String secretAttempt = "SuperSecretWrongPass#999";

        mockMvc.perform(post("/api/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"" + secretAttempt + "\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=AUTH_LOGIN_FAILURE") && msg.contains("actor=admin"))
                .noneMatch(msg -> msg.contains(secretAttempt));
    }

    @Test
    void logSanitizerPreventsCrlfLogInjection() throws Exception {
        mockMvc.perform(post("/api/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"attacker\\r\\n[SECURITY_EVENT] type=FORGED\",\"password\":\"12345678\"}"))
                .andExpect(status().isNotFound());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=AUTH_LOGIN_FAILURE"))
                .noneMatch(msg -> msg.contains("\n") || msg.contains("\r"));
    }

    @Test
    void tamperedJwtTokenIsLoggedWithoutLeakingRawToken() throws Exception {
        String forgedToken = "eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJhZG1pbiJ9.forgedsignature12345";

        mockMvc.perform(get("/api/admin/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + forgedToken))
                .andExpect(status().isUnauthorized());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=AUTH_INVALID_TOKEN"))
                .anyMatch(msg -> msg.contains("type=UNAUTHORIZED_ACCESS"))
                .noneMatch(msg -> msg.contains(forgedToken));
    }

    @Test
    void suspiciousSqliAndXssQueryParamsEmitHighSeveritySecurityLogs() throws Exception {
        mockMvc.perform(get("/api/admin/device")
                        .param("q", "' OR '1'='1' --")
                        .param("filter", "<script>alert('xss')</script>"))
                .andExpect(status().isOk());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=SUSPICIOUS_INPUT") && msg.contains("SQL injection"))
                .anyMatch(msg -> msg.contains("type=SUSPICIOUS_INPUT") && msg.contains("XSS payload"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void validationFailureEmitsSecurityLog() throws Exception {
        mockMvc.perform(post("/api/admin/employee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userName\":\"newemp\",\"email\":\"not-an-email\",\"password\":\"123\",\"roles\":[\"EMPLOYEE\"]}"))
                .andExpect(status().isBadRequest());

        assertThat(securityAppender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(msg -> msg.contains("type=VALIDATION_FAILURE") && msg.contains("actor=admin"));
    }
}
