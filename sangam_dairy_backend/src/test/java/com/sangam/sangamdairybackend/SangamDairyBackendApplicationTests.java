package com.sangam.sangamdairybackend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_integration_test",
    "spring.datasource.username=postgres",
    "spring.datasource.password=${DB_TEST_PASSWORD}",
    "spring.flyway.enabled=false",
    "support.service-jwt.secret=U2FuZ2FtRGFpcnlJbnRlZ3JhdGlvblRlc3RTZWNyZXRLZXkzMkJ5dGVzISE=",
    "support.service-jwt.issuer=test-integration",
    "support.service-jwt.audience=test-integration-audience",
    "support.service-jwt.subject=test-integration-subject",
    "support.service-jwt.scope=test-integration-scope",
    "spring.jpa.hibernate.ddl-auto=validate"
})
class SangamDairyBackendApplicationTests {

    @Test
    void contextLoads() {
    }
}