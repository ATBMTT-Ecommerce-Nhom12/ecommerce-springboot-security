package com.thietbi247.backend.access;

import com.thietbi247.backend.service.NotificationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/access-fixtures.sql")
class AccessControlRegressionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired EntityManager entities;
    @Autowired NotificationService notifications;

    // Only the synthetic cases below are recorded. No request headers, credentials or real users.
    private MvcResult record(String actor, String method, String path, String body) throws Exception {
        var call = request(HttpMethod.valueOf(method), "/api/admin/" + path);
        if (body != null) {
            call.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        var result = mvc.perform(call).andReturn();
        var response = result.getResponse();
        System.out.printf("ACL | %s | %s %s | %s | %d | %s%n", actor, method,
                result.getRequest().getRequestURI(), body == null ? "-" : body,
                response.getStatus(), response.getContentAsString(StandardCharsets.UTF_8));
        return result;
    }

    @Test
    void anonymousHistory() throws Exception {
        status().isUnauthorized().match(record("guest", "GET", "history/myInfo", null));
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void personalHistory() throws Exception {
        var result = record("alice", "GET", "history/myInfo", null);
        status().isOk().match(result);
        jsonPath("$.data[*].user.id").value(org.hamcrest.Matchers.contains("ua", "ua")).match(result);
    }

    @Test
    @WithMockUser(username = "tech", roles = "TECHNICIAN")
    void technicianHasNoEmployeeHistory() throws Exception {
        status().isForbidden().match(record("tech", "GET", "history/my-error-report", null));
    }

    @ParameterizedTest
    @CsvSource({"GET,history", "GET,approval", "GET,return_device", "DELETE,return_device",
            "GET,task/history", "GET,notification", "GET,request_borrow"})
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void adminOperations(String method, String path) throws Exception {
        status().isForbidden().match(record("alice", method, path, null));
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void cannotDecideAnotherEmployeesRequest() throws Exception {
        var result = record("alice", "PUT", "approval", """
                {"id":"apb","status":"APPROVED"}""");
        entities.flush();
        assertThat(sql.queryForObject("select status from approval where id='apb'", String.class))
                .isEqualTo("PENDING");
        assertThat(sql.queryForObject("select count(*) from notification", Integer.class)).isEqualTo(2);
        status().isForbidden().match(result);
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void noticeById() throws Exception {
        var result = record("alice", "DELETE", "notification/nb", null);
        entities.flush();
        assertThat(countBobNotice()).isOne();
        status().isNotFound().match(result);
        jsonPath("$.status").value("NOT_FOUND").match(result);
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void noticeServiceChecksOwnerEvenWithoutController() {
        var error = catchThrowable(() -> notifications.deleteNotification("nb"));
        entities.flush();
        int remaining = countBobNotice();
        System.out.printf("ACL | alice | SERVICE deleteNotification(nb) | - | %s | nb.rows=%d%n",
                error == null ? "returned" : error.getClass().getSimpleName(), remaining);
        assertThat(remaining).isOne();
        assertThat(error).isNotNull();
    }

    private int countBobNotice() {
        return sql.queryForObject("select count(*) from notification where id='nb'", Integer.class);
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void cannotCancelAnotherBorrow() throws Exception {
        var result = record("alice", "DELETE", "request_borrow/pb", null);
        status().isNotFound().match(result);
        entities.flush();
        assertThat(sql.queryForObject("select count(*) from request_borrow where id='pb'", Integer.class)).isOne();
    }

    @ParameterizedTest
    @CsvSource({"return_device", "error_report"})
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void cannotModifyBobsHistory(String path) throws Exception {
        var result = record("alice", "POST", path, """
                {"requestBorrow_id":"bb"}""");
        entities.flush();
        int changes = sql.queryForObject("""
                select count(*) from history where id='hb' and (return_date is not null or error_date is not null)
                """, Integer.class);
        int approvals = sql.queryForObject("select count(*) from approval", Integer.class);
        int histories = sql.queryForObject("select count(*) from history", Integer.class);
        System.out.printf("ACL | alice | DB %s | - | flush | hb.changed=%d approvals=%d histories=%d%n",
                path, changes, approvals, histories);
        status().isNotFound().match(result);
        assertThat(changes).isZero();
        assertThat(approvals).isEqualTo(4);
        assertThat(histories).isEqualTo(4);
        assertThat(sql.queryForObject("select count(*) from return_device", Integer.class)).isZero();
        assertThat(sql.queryForObject("select count(*) from error_report", Integer.class)).isZero();
    }
}
