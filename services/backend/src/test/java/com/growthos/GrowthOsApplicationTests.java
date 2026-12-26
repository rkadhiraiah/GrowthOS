package com.growthos;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class GrowthOsApplicationTests {

    @Test
    void contextLoadsWithoutDockerOrPaidApis() {
        // Verifies Spring Boot context boots cleanly under the offline 'test' profile.
    }
}
