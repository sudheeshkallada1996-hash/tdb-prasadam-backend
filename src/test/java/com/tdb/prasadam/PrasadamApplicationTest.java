package com.tdb.prasadam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@Import(PrasadamApplicationTest.ThreadProbe.class)
class PrasadamApplicationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @RestController
    static class ThreadProbe {
        @GetMapping("/test/virtual")
        boolean virtual() {
            return Thread.currentThread().isVirtual();
        }
    }

    @Autowired
    TestRestTemplate http;

    @Test
    void readinessIncludesDatabase() {
        var readiness = http.getForEntity("/actuator/health/readiness", String.class);
        assertThat(readiness.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(readiness.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void flywayInitializesPostgres(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject(
                "select to_regclass('flyway_schema_history') is not null", Boolean.class)).isTrue();
    }

    @Test
    void httpRequestsUseConfiguredThreadMode(
            @Value("${spring.threads.virtual.enabled}") boolean enabled) {
        var response = http.getForEntity("/test/virtual", String.class);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isEqualTo(Boolean.toString(enabled));
    }
}
