package com.tdb.prasadam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "prasadam.auth.jwt-secret=production-profile-test-secret-0123456789")
@ActiveProfiles("prod")
@Import(PrasadamApplicationTest.Database.class)
class ProductionProfileTest {

    @Test
    void productionDoesNotPublishDocumentation(@Autowired TestRestTemplate http) {
        for (String path : new String[]{"/v3/api-docs", "/swagger-ui/index.html", "/swagger-ui.html"}) {
            assertThat(http.getForEntity(path, String.class).getStatusCode())
                    .as(path).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
