package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tdb.prasadam.entity.Account;
import com.tdb.prasadam.entity.Counter;
import com.tdb.prasadam.entity.RoleAssignment;
import com.tdb.prasadam.entity.StaffRole;
import com.tdb.prasadam.entity.Temple;
import com.tdb.prasadam.repository.AccountRepository;
import com.tdb.prasadam.repository.CounterRepository;
import com.tdb.prasadam.repository.RoleAssignmentRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.security.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PrasadamApplicationTest.Database.class)
abstract class ApiTestSupport {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    record Reply(int status, String raw, JsonNode body) {}

    @Value("${local.server.port}")
    int port;
    @Autowired
    TempleRepository temples;
    @Autowired
    CounterRepository counters;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    AccountRepository accounts;
    @Autowired
    RoleAssignmentRepository roles;
    @Autowired
    AccessTokens tokens;

    private Long adminId;
    String adminToken;

    /** Requests are sent as an admin of every temple the test creates, unless a test says otherwise. */
    @BeforeEach
    void signInAsAdmin() {
        adminId = accounts.save(new Account(randomPhone())).getId();
        adminToken = tokens.issue(adminId);
    }

    static String randomPhone() {
        return "+91" + ThreadLocalRandom.current().nextLong(6_000_000_000L, 10_000_000_000L);
    }

    /** A new person holding the role at the temple, or an ordinary devotee when the role is null. */
    String tokenFor(long temple, StaffRole role, String phone) {
        Long account = accounts.save(new Account(phone)).getId();
        if (role != null) {
            roles.save(new RoleAssignment(account, temple, role));
        }
        return tokens.issue(account);
    }

    long temple() {
        String code = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long id = temples.save(new Temple(code, "Test temple")).getId();
        counters.save(new Counter(id, "PAMBA", "Pamba"));
        roles.save(new RoleAssignment(adminId, id, StaffRole.ADMIN));
        return id;
    }

    long item(long temple, String name, String price, boolean active) throws Exception {
        var reply = send("POST", temple, "/items", itemBody(name, price, active));
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().at("/data/id").asLong();
    }

    static String itemBody(String name, String price, boolean active) {
        return "{\"name\":\"%s\",\"price\":%s,\"active\":%s}".formatted(name, price, active);
    }

    static String line(long itemId, int quantity) {
        return "{\"itemId\":%d,\"quantity\":%d}".formatted(itemId, quantity);
    }

    static String orderBody(String name, String phone, String date, String counter, String lines) {
        return """
                {"devoteeName":"%s","phone":"%s","collectionDate":"%s","counterCode":"%s","lines":[%s]}"""
                .formatted(name, phone, date, counter, lines);
    }

    Reply order(long temple, String lines) throws Exception {
        return send("POST", temple, "/orders",
                orderBody("Lakshmi Nair", "9876543210", tomorrow(), "PAMBA", lines));
    }

    static String tomorrow() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1).toString();
    }

    void invalid(long temple, String body, String field) throws Exception {
        failed(send("POST", temple, "/orders", body), 400, "VALIDATION_ERROR", field);
    }

    static void failed(Reply reply, int status, String code, String field) {
        assertThat(reply.status()).isEqualTo(status);
        assertThat(reply.body().path("success").asBoolean(true)).isFalse();
        assertThat(reply.body().path("code").asText()).isEqualTo(code);
        assertThat(reply.body().path("message").asText()).isNotBlank();
        assertThat(reply.body().path("requestId").asText()).isNotBlank();
        if (field != null) {
            assertThat(reply.body().path("errors").has(field)).isTrue();
        }
    }

    Reply send(String method, long temple, String path, String body) throws Exception {
        // Placing an order needs a key. Tests about keys pass their own through the other method.
        Map<String, String> headers = method.equals("POST") && path.equals("/orders")
                ? Map.of("Idempotency-Key", UUID.randomUUID().toString())
                : Map.of();
        return send(method, temple, path, body, headers);
    }

    Reply send(String method, long temple, String path, String body, Map<String, String> headers) throws Exception {
        var all = new HashMap<String, String>();
        all.put("Authorization", "Bearer " + adminToken);
        all.putAll(headers);
        return call(method, "/api/v1/temples/" + temple + path, body, all);
    }

    /** Sends exactly the headers given, so a test can act as someone else or as nobody. */
    Reply call(String method, String path, String body, Map<String, String> headers) throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");
        headers.forEach(builder::header);
        var request = builder.method(method, publisher).build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body(), JSON.readTree(response.body()));
    }
}
