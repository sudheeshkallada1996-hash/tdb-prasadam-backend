package com.tdb.prasadam;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.tdb.prasadam.entity.Account;
import com.tdb.prasadam.repository.AccountRepository;
import com.tdb.prasadam.security.AccessTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@Import(ApiFixture.class)
class PrasadamApplicationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @Autowired
    TestRestTemplate http;
    @Autowired
    AccountRepository accounts;
    @Autowired
    AccessTokens tokens;

    @BeforeEach
    void signIn() {
        String token = tokens.issue(accounts.save(new Account(ApiTestSupport.randomPhone())).getId());
        http.getRestTemplate().setInterceptors(List.of((request, body, execution) -> {
            request.getHeaders().setBearerAuth(token);
            return execution.execute(request, body);
        }));
    }

    @Test
    void anythingNotListedAsPublicNeedsAToken() {
        http.getRestTemplate().setInterceptors(List.of());
        for (String path : new String[]{"/unknown", "/test/virtual", "/api/v1/temples/1/items"}) {
            var response = http.getForEntity(path, JsonNode.class);
            verifyFailure(response, 401, "UNAUTHENTICATED");
            assertThat(response.getHeaders().getFirst("WWW-Authenticate")).isEqualTo("Bearer");
        }
    }

    @Test
    void theWebPagesNeedNoToken() {
        http.getRestTemplate().setInterceptors(List.of());
        for (String path : new String[]{"/", "/app.js", "/app.css"}) {
            assertThat(http.getForEntity(path, String.class).getStatusCode().value()).isEqualTo(200);
        }
    }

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

    @Test
    void livenessIsAvailable() {
        assertThat(http.getForObject("/actuator/health/liveness", JsonNode.class)
                .path("status").asText()).isEqualTo("UP");
    }

    @Test
    void uniqueRequestIdsAndIndianBusinessDate() {
        var before = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        var response = http.getForEntity("/api/v1/status", JsonNode.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().path("success").asBoolean()).isTrue();
        assertThat(response.getBody().at("/data/service").asText()).isEqualTo("prasadam-backend");
        assertThat(response.getBody().at("/data/businessZone").asText()).isEqualTo("Asia/Kolkata");
        assertThat(response.getBody().at("/data/businessDate").asText())
                .isIn(before.toString(), LocalDate.now(ZoneId.of("Asia/Kolkata")).toString());
        String first = verifyRequestId(response);
        assertThat(verifyRequestId(http.getForEntity("/api/v1/status", JsonNode.class)))
                .isNotEqualTo(first);
    }

    @Test
    void rejectsInvalidQuantitiesWithFieldErrors() {
        var response = http.postForEntity("/test/input", Map.of("quantity", 0), JsonNode.class);
        verifyFailure(response, 400, "VALIDATION_ERROR");
        assertThat(response.getBody().at("/errors/quantity").asText()).isEqualTo("Must be positive");
    }

    @Test
    void rejectsMalformedJsonAndFractionalIntegers() {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        for (String json : new String[]{"{", "{\"quantity\":1.5}"}) {
            var request = new HttpEntity<>(json, headers);
            verifyFailure(http.postForEntity("/test/input", request, JsonNode.class), 400, "INVALID_JSON");
        }
    }

    @Test
    void preservesHttpAndDomainFailureSemantics() {
        verifyFailure(http.getForEntity("/unknown", JsonNode.class), 404, "NOT_FOUND");
        verifyFailure(http.getForEntity("/test/missing", JsonNode.class), 404, "NOT_FOUND");
        verifyFailure(http.getForEntity("/test/conflict", JsonNode.class), 409, "ALREADY_EXISTS");
        var method = http.getForEntity("/test/input", JsonNode.class);
        verifyFailure(method, 405, "METHOD_NOT_ALLOWED");
        assertThat(method.getHeaders().getFirst("Allow")).contains("POST");
    }

    @Test
    void internalDetailsAreNeverSentToTheCaller() {
        var response = http.getForEntity("/test/unexpected", JsonNode.class);
        verifyFailure(response, 500, "INTERNAL_ERROR");
        assertThat(response.getBody().toString()).doesNotContain("Internal detail", "IllegalStateException");
    }

    @Test
    void swaggerDocumentsOnlyPublicApiRoutes() {
        var spec = http.getForObject("/v3/api-docs", JsonNode.class);
        assertThat(spec.at("/info/title").asText()).isEqualTo("TDB Prasadam API");
        assertThat(spec.path("paths").has("/api/v1/status")).isTrue();
        assertThat(spec.path("paths").has("/test/virtual")).isFalse();
        assertThat(http.getForObject("/swagger-ui/index.html", String.class)).contains("swagger-ui");
    }

    @Test
    void databaseTimeoutsAreApplied(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("show lock_timeout", String.class)).isEqualTo("3s");
        assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("15s");
    }

    private static void verifyFailure(ResponseEntity<JsonNode> response, int status, String code) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        JsonNode body = response.getBody();
        assertThat(body.get("success").booleanValue()).isFalse();
        assertThat(body.get("status").intValue()).isEqualTo(status);
        assertThat(body.get("code").asText()).isEqualTo(code);
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.get("errors").isObject()).isTrue();
        verifyRequestId(response);
    }

    private static String verifyRequestId(ResponseEntity<JsonNode> response) {
        String id = response.getHeaders().getFirst("X-Request-ID");
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
        assertThat(response.getBody().path("requestId").asText()).isEqualTo(id);
        assertThat(Instant.parse(response.getBody().path("timestamp").asText())).isNotNull();
        return id;
    }
}
