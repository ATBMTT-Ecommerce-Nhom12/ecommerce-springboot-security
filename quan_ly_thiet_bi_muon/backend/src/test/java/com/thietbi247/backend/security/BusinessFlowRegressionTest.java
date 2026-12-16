package com.thietbi247.backend.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end regression suite verifying that core business workflows remain
 * intact after path normalization, Actuator hardening, and security logging.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BusinessFlowRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullBorrowApproveReportReturnAndLogoutFlowRemainsIntact() throws Exception {
        // 1. Public catalog endpoints remain accessible without login
        mockMvc.perform(get("/api/admin/category"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/device"))
                .andExpect(status().isOk());

        // 2. Admin logs in via JWT and verifies token introspection + myinfo
        String adminToken = loginAndGetToken("admin", "admin");
        mockMvc.perform(post("/api/auth/introspect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + adminToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true));

        mockMvc.perform(get("/api/admin/employee/myinfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userName").value("admin"));

        // 3. Admin creates Category, Device, and Employee
        MvcResult catResult = mockMvc.perform(post("/api/admin/category")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category_name\":\"Laptop Van Phong\",\"status\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        String categoryId = readDataField(catResult, "id");

        MvcResult deviceResult = mockMvc.perform(post("/api/admin/device")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productName": "ThinkPad T14",
                                  "quantity": 5,
                                  "status": "AVAILABLE",
                                  "image": "https://res.cloudinary.com/demo/image/upload/thinkpad.png",
                                  "description": "Laptop cho nhan vien",
                                  "categoryId": "%s"
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isCreated())
                .andReturn();
        String deviceId = readDataField(deviceResult, "id");

        mockMvc.perform(post("/api/admin/employee")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userName": "reg_emp",
                                  "email": "reg_emp@thietbi247.local",
                                  "password": "Password123!",
                                  "phone": "0901234567",
                                  "address": "Da Nang",
                                  "room": 202,
                                  "roles": ["EMPLOYEE"]
                                }
                                """))
                .andExpect(status().isCreated());

        // 4. Employee logs in and creates a borrow request
        String empToken = loginAndGetToken("reg_emp", "Password123!");
        String dueDate = LocalDateTime.now().plusDays(5).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));

        MvcResult borrowResult = mockMvc.perform(post("/api/admin/request_borrow")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "borrowReason": "Cong tac khach hang",
                                  "dueDate": "%s",
                                  "device_id": "%s"
                                }
                                """.formatted(dueDate, deviceId)))
                .andExpect(status().isCreated())
                .andReturn();
        String requestBorrowId = readDataField(borrowResult, "id");
        assertThat(requestBorrowId).isNotBlank();

        mockMvc.perform(get("/api/admin/request_borrow/myInfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(requestBorrowId));

        // 5. Admin lists pending approvals and approves the borrow request
        MvcResult approvalsResult = mockMvc.perform(get("/api/admin/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode approvalsData = objectMapper.readTree(approvalsResult.getResponse().getContentAsString()).path("data");
        assertThat(approvalsData.isArray()).isTrue();
        assertThat(approvalsData.size()).isGreaterThanOrEqualTo(1);
        String approvalId = approvalsData.get(0).path("id").asText();

        mockMvc.perform(put("/api/admin/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "%s",
                                  "status": "APPROVED"
                                }
                                """.formatted(approvalId)))
                .andExpect(status().isOk());

        // 6. Employee submits error report & return request, checks personal history & notifications
        mockMvc.perform(post("/api/admin/error_report")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Ban phim bi keu nhe",
                                  "requestBorrow_id": "%s"
                                }
                                """.formatted(requestBorrowId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/admin/return_device")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestBorrow_id": "%s"
                                }
                                """.formatted(requestBorrowId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/admin/history/myInfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/notification/myinfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/notification/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isOk());

        // 7. Employee logs out and revoked token is immediately rejected
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + empToken + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/employee/myinfo")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + empToken))
                .andExpect(status().isUnauthorized());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = readDataField(result, "token");
        assertThat(token).isNotBlank();
        return token;
    }

    private String readDataField(MvcResult result, String field) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path(field).asText();
    }
}
