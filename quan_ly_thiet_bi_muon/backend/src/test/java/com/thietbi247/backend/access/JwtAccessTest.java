package com.thietbi247.backend.access;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.config.impl.CustomJwtDecoder;
import com.thietbi247.backend.entity.Permission;
import com.thietbi247.backend.entity.Role;
import com.thietbi247.backend.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:jwt;MODE=MySQL;NON_KEYWORDS=USER,ROLE")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class JwtAccessTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    private String login(String account) throws Exception {
        String password = UUID.randomUUID().toString();
        sql.update("update user set password = ? where user_name = ?", encoder.encode(password), account);
        var result = mvc.perform(post("/api/auth/token").contentType(APPLICATION_JSON)
                        .content(json.createObjectNode().put("username", account).put("password", password).toString()))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).path("data").path("token").asText();
    }

    @Test
    @Sql("/access-fixtures.sql")
    void signedTokensRespectOwnershipRoleChangesAndLogoutAcrossCommittedRequests() throws Exception {
        String employee = login("alice");
        String admin = login("manager");
        mvc.perform(get("/api/admin/history/myInfo").header(HttpHeaders.AUTHORIZATION, "Bearer " + employee))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].user.id").value("ua"));
        mvc.perform(get("/api/admin/approval").header(HttpHeaders.AUTHORIZATION, "Bearer " + employee))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value("FORBIDDEN"));
        mvc.perform(put("/api/admin/approval").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("""
                                {"id":"apa","status":"APPROVED"}"""))
                .andExpect(status().isOk());
        assertThat(sql.queryForObject("select status from approval where id='apa'", String.class))
                .isEqualTo("APPROVED");
        assertThat(sql.queryForObject("select user_id from notification where approval_id='apa'", String.class))
                .isEqualTo("ua");

        mvc.perform(post("/api/admin/return_device").header(HttpHeaders.AUTHORIZATION, "Bearer " + employee)
                        .contentType(APPLICATION_JSON).content("""
                                {"requestBorrow_id":"pa"}"""))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.user.id").value("ua"));
        assertThat(sql.queryForObject("select count(*) from history where id='hpa' and return_date is not null",
                Integer.class)).isOne();

        sql.update("delete from user_roles where user_id='um'");
        mvc.perform(get("/api/admin/approval").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isUnauthorized());

        String body = json.createObjectNode().put("token", employee).toString();
        mvc.perform(post("/api/auth/introspect").contentType(APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.data.valid").value(true));
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + employee)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/employee/myinfo").header(HttpHeaders.AUTHORIZATION, "Bearer " + employee))
                .andExpect(status().isUnauthorized()).andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        mvc.perform(post("/api/auth/introspect").contentType(APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.data.valid").value(false));
    }

    @Test
    void malformedBearerIsUnauthenticated() throws Exception {
        mvc.perform(get("/api/admin/history/myInfo").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void permissionNamesCannotGrantRoles() {
        var role = new Role("EMPLOYEE", "", Set.of(
                new Permission("READ", ""), new Permission("ROLE_ADMIN", ""), new Permission("X ROLE_ADMIN", "")));
        var user = User.builder().roles(Set.of(role)).build();
        assertThat(CustomJwtDecoder.scope(user)).isEqualTo("READ ROLE_EMPLOYEE");
    }
}
