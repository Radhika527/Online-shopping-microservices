package com.shopping.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "security.jwt.secret=test-only-secret-key-with-more-than-32-bytes-for-gateway-tests"
        }
)
class ApiGatewayApplicationTests {

    @Test
    void contextLoads() {
    }
}
