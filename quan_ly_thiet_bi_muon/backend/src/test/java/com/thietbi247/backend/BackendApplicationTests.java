package com.thietbi247.backend;

import com.thietbi247.backend.scheduler.DueDateScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTests {

    @MockitoBean
    DueDateScheduler dueDateScheduler;

    @Test
    void contextLoads() {
    }

}
