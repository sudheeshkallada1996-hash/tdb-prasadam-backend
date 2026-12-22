package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tdb.prasadam.entity.Counter;
import com.tdb.prasadam.entity.Temple;
import com.tdb.prasadam.repository.CounterRepository;
import com.tdb.prasadam.repository.TempleRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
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

    long temple() {
        String code = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long id = temples.save(new Temple(code, "Test temple")).getId();
        counters.save(new Counter(id, "PAMBA", "Pamba"));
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
        return send(method, temple, path, body, Map.of());
    }

    Reply send(String method, long temple, String path, String body, Map<String, String> headers) throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        var builder = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/temples/" + temple + path))
                .header("Content-Type", "application/json");
        headers.forEach(builder::header);
        var request = builder.method(method, publisher).build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body(), JSON.readTree(response.body()));
    }
}
