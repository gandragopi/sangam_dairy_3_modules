package com.sangam.sangamdairybackend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseSafetyInitializer.class)
class SangamDairyBackendApplicationTests {

    @Test
    void contextLoads() {
    }
}