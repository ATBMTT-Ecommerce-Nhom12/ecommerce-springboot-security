package com.thietbi247.backend.access;

import com.thietbi247.backend.dto.responsitory.ChatAIReponse;
import com.thietbi247.backend.service.ChatAIService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * [AFTER - Task DoS] Kiểm thử tích hợp cho RateLimitFilter:
 * xác nhận luồng hợp lệ trong ngưỡng trả về 200/201, vượt ngưỡng trả về 429 kèm Retry-After & JSON chuẩn,
 * bỏ qua CORS preflight (OPTIONS) và tách biệt bucket theo từng IP.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/access-fixtures.sql")
@TestPropertySource(properties = {
        "app.rate-limit.auth-token-capacity=2",
        "app.rate-limit.chat-ai-capacity=2",
        "app.rate-limit.device-get-capacity=3",
        "app.rate-limit.refill-period-seconds=60",
        "app.rate-limit.bucket-ttl-millis=600000"
})
class RateLimitFilterTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChatAIService chatAIService;

    @Test
    void deviceGetAllowsWithinLimitAndReturns429WhenExceeded() throws Exception {
        String ip = "10.0.0.11";
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/admin/device").with(req -> {
                req.setRemoteAddr(ip);
                return req;
            })).andExpect(status().isOk());
        }

        // Request thứ 4 vượt ngưỡng 3 -> phải trả về 429 + Retry-After + JSON chuẩn
        mvc.perform(get("/api/admin/device/Laptop").with(req -> {
            req.setRemoteAddr(ip);
            return req;
        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value(1012))
                .andExpect(jsonPath("$.status").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.message").isNotEmpty());

        // IP khác không bị ảnh hưởng bởi bucket của IP đã vượt ngưỡng
        mvc.perform(get("/api/admin/device").with(req -> {
            req.setRemoteAddr("10.0.0.12");
            return req;
        })).andExpect(status().isOk());
    }

    @Test
    void authTokenReturns429WhenExceededAndOptionsIsNotRateLimited() throws Exception {
        String ip = "10.0.0.21";
        String body = """
                {"userName":"nonexistent","password":"wrong"}""";

        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .with(req -> {
                        req.setRemoteAddr(ip);
                        return req;
                    }))
                    .andExpect(status().is(not(429)));
        }

        // Request thứ 3 vượt ngưỡng 2 -> 429
        mvc.perform(post("/api/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value(1012))
                .andExpect(jsonPath("$.status").value("TOO_MANY_REQUESTS"));

        // CORS preflight OPTIONS phải luôn được bỏ qua ngay cả khi IP đã hết token
        mvc.perform(options("/api/auth/token")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }))
                .andExpect(status().is(not(429)));
    }

    @Test
    void chatAiAllowsValidFlowAndReturns429WhenExceeded() throws Exception {
        when(chatAIService.chatImageOptional(any(), anyString()))
                .thenReturn(ChatAIReponse.builder().message("<p>Xin chào</p>").build());

        String ip = "10.0.0.31";
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/chat_AI")
                    .param("message", "Thiết bị còn sẵn?")
                    .with(req -> {
                        req.setRemoteAddr(ip);
                        return req;
                    }))
                    .andExpect(status().isOk());
        }

        // Request thứ 3 vượt ngưỡng 2 -> 429
        mvc.perform(post("/api/chat_AI")
                .param("message", "Spam")
                .with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value(1012))
                .andExpect(jsonPath("$.status").value("TOO_MANY_REQUESTS"));
    }
}
