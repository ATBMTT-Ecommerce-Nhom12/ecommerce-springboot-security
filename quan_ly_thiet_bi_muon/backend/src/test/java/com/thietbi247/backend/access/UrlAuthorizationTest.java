package com.thietbi247.backend.access;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/access-fixtures.sql")
class UrlAuthorizationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired EntityManager entities;

    @ParameterizedTest
    @ValueSource(strings = {"device", "device/laptop", "category"})
    void publicCatalogueIsReadable(String path) throws Exception {
        mvc.perform(get("/api/admin/" + path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"category", "employee", "device", "return_device", "request_borrow"})
    void anonymousWriteRequiresLoginBeforeValidation(String path) throws Exception {
        mvc.perform(post("/api/admin/" + path)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    @CsvSource({
            "GET,history/request", "GET,history/return", "GET,history/error", "GET,approval/REQUEST_BORROW",
            "GET,employee/ub", "GET,employee", "GET,role", "GET,error_report", "GET,error_report/hanlde",
            "GET,task/my_task", "GET,task/my_task_history", "PUT,task", "POST,task",
            "POST,category", "POST,device", "POST,employee", "POST,permission", "POST,device/upload-image",
            "DELETE,permission/READ", "DELETE,request_borrow", "DELETE,notification", "DELETE,error_report"
    })
    void employeesCannotUseOtherRolesRoutes(String method, String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), "/api/admin/" + path))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("FORBIDDEN")).andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @WithMockUser(username = "alice", roles = "EMPLOYEE")
    void unlistedRoutesAndAdminUploadAreClosed() throws Exception {
        mvc.perform(get("/api/unlisted")).andExpect(status().isForbidden());
        mvc.perform(post("/api/images/upload")).andExpect(status().isForbidden());
    }

    @Test
    void browserPreflightDoesNotGrantTheOperation() throws Exception {
        mvc.perform(options("/api/admin/approval")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(put("/api/admin/approval").header("Origin", "http://localhost:5173"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "tech", roles = "TECHNICIAN")
    void techniciansOnlyUpdateAssignedTasks() throws Exception {
        sql.update("insert into error_report(id, request_borrow_id, user_id) values ('r1','ba','ua'),('r2','bb','ub')");
        sql.update("""
                insert into task(task_id, report_id, technician, assigned_by, task_status, device_id) values
                ('t1','r1','ut','um','ASSIGNED','d1'), ('t2','r2','uo','um','ASSIGNED','d1')
                """);
        mvc.perform(get("/api/admin/task/my_task")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains("t1")));
        mvc.perform(put("/api/admin/task").contentType(APPLICATION_JSON).content("""
                {"id":"t1","status":"IN_PROGRESS"}""")).andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/admin/task/my_task_progress")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains("t1")));
        mvc.perform(get("/api/admin/task/my_task_history")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].assignedTo", contains("tech")));
        mvc.perform(put("/api/admin/task").contentType(APPLICATION_JSON).content("""
                {"id":"t2","status":"IN_PROGRESS"}""")).andExpect(status().isNotFound());
        entities.flush();
        assertThat(sql.queryForObject("select task_status from task where task_id='t2'", String.class)).isEqualTo("ASSIGNED");
        assertThat(sql.queryForObject("select count(*) from task_history where task_id='t2'", Integer.class)).isZero();
    }

    @Test
    @WithMockUser(username = "manager", roles = "ADMIN")
    void adminWithoutEmployeeRoleDoesNotActAsAnOwner() throws Exception {
        mvc.perform(get("/api/admin/return_device")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/employee/myinfo")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/notification/myinfo")).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/return_device")).andExpect(status().isForbidden());
    }
}
