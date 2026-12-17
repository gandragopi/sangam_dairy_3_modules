package com.sangam.sangamdairybackend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@org.springframework.test.context.ContextConfiguration(
    initializers = com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer.class
)
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test",
    "spring.datasource.username=sangam_dairy_customer_security_test_user",
    "spring.datasource.password=${CUSTOMER_SECURITY_TEST_DB_PASSWORD}",
    "spring.flyway.enabled=true",
    "spring.flyway.clean-disabled=true",
    "spring.flyway.validate-on-migrate=true",
    "spring.flyway.baseline-on-migrate=false",
    "spring.flyway.out-of-order=false",
    "spring.sql.init.mode=never",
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