package com.sangam.sangamdairybackend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"support.service-jwt.secret=VGhpc0lzQVRlc3RPbmx5U2VjcmV0S2V5Rm9yS2V5MTIzNDU2Nzg5MA==", "support.service-jwt.issuer=test", "support.service-jwt.audience=test", "support.service-jwt.subject=test", "support.service-jwt.scope=test"})
class SangamDairyBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}


