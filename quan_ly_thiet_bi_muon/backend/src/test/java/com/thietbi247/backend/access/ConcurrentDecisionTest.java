package com.thietbi247.backend.access;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:decisions;MODE=MySQL;NON_KEYWORDS=USER,ROLE")
@AutoConfigureMockMvc
class ConcurrentDecisionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;

    @Test
    @Sql("/access-fixtures.sql")
    void simultaneousDecisionsProduceOneNotification() throws Exception {
        var ready = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> decide = () -> {
                ready.await(10, TimeUnit.SECONDS);
                return mvc.perform(put("/api/admin/approval").with(user("manager").roles("ADMIN"))
                                .contentType(APPLICATION_JSON).content("""
                                        {"id":"apb","status":"APPROVED"}"""))
                        .andReturn().getResponse().getStatus();
            };
            var first = pool.submit(decide);
            var second = pool.submit(decide);
            assertThat(new int[]{first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(200, 409);
            assertThat(sql.queryForObject("select status from approval where id='apb'", String.class))
                    .isEqualTo("APPROVED");
            assertThat(sql.queryForObject("select count(*) from notification where approval_id='apb'", Integer.class))
                    .isOne();
        } finally {
            pool.shutdownNow();
        }
    }
}
