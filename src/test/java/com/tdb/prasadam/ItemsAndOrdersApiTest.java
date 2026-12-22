package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tdb.prasadam.catalogue.Counter;
import com.tdb.prasadam.catalogue.CounterRepository;
import com.tdb.prasadam.catalogue.Temple;
import com.tdb.prasadam.catalogue.TempleRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PrasadamApplicationTest.Database.class)
class ItemsAndOrdersApiTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    private record Reply(int status, String raw, JsonNode body) {}

    @Value("${local.server.port}")
    int port;
    @Autowired
    TempleRepository temples;
    @Autowired
    CounterRepository counters;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void twoAravanaAndOneAppamTotal250() throws Exception {
        long temple = temple();
        long aravana = item(temple, "Aravana", "100", true);
        long appam = item(temple, "Appam", "50", true);

        var placed = order(temple, line(aravana, 2) + "," + line(appam, 1));

        assertThat(placed.status()).isEqualTo(201);
        assertThat(placed.raw()).contains("\"total\":250.00");
        var fetched = send("GET", temple, "/orders/" + placed.body().at("/data/id").asLong(), null);
        assertThat(fetched.status()).isEqualTo(200);
        assertThat(fetched.raw()).contains("\"total\":250.00");
        assertThat(fetched.body().at("/data/devoteeName").asText()).isEqualTo("Lakshmi Nair");
        assertThat(fetched.body().at("/data/phone").asText()).isEqualTo("+919876543210");
        assertThat(fetched.body().at("/data/counterCode").asText()).isEqualTo("PAMBA");
        assertThat(fetched.body().at("/data/collectionDate").asText()).isEqualTo(tomorrow());
        assertThat(fetched.body().at("/data/status").asText()).isEqualTo("CONFIRMED");
        assertThat(fetched.body().at("/data/lines").size()).isEqualTo(2);
        assertThat(fetched.body().at("/data/lines/0/itemName").asText()).isEqualTo("Aravana");
        assertThat(fetched.raw()).contains("\"lineTotal\":200.00");
    }

    @Test
    void inactiveItemIsRejectedAndNothingIsSaved() throws Exception {
        long temple = temple();
        long active = item(temple, "Aravana", "100", true);
        long inactive = item(temple, "Appam", "50", false);

        var reply = order(temple, line(active, 1) + "," + line(inactive, 1));

        failed(reply, 422, "ITEM_NOT_AVAILABLE", "lines[1].itemId");
        assertThat(jdbc.queryForObject("select count(*) from orders where temple_id = ?", Long.class, temple))
                .isEqualTo(0L);
    }

    @Test
    void unknownItemsAndItemsFromAnotherTempleAreRejected() throws Exception {
        long temple = temple();
        long foreign = item(temple(), "Aravana", "100", true);

        failed(order(temple, line(foreign, 1)), 422, "ITEM_NOT_AVAILABLE", "lines[0].itemId");
        failed(order(temple, line(-1, 1)), 422, "ITEM_NOT_AVAILABLE", "lines[0].itemId");
    }

    @Test
    void priceAndNameChangesLeaveOldOrdersUnchanged() throws Exception {
        long temple = temple();
        long aravana = item(temple, "Aravana", "100", true);
        long orderId = order(temple, line(aravana, 2)).body().at("/data/id").asLong();

        var changed = send("PATCH", temple, "/items/" + aravana, "{\"name\":\"Aravana tin\",\"price\":120.50}");
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.raw()).contains("\"price\":120.50");
        assertThat(changed.body().at("/data/active").asBoolean()).isTrue();

        var old = send("GET", temple, "/orders/" + orderId, null);
        assertThat(old.raw()).contains("\"total\":200.00");
        assertThat(old.body().at("/data/lines/0/itemName").asText()).isEqualTo("Aravana");
        assertThat(order(temple, line(aravana, 2)).raw()).contains("\"total\":241.00");
    }

    @Test
    void repeatedItemsAreCombinedAndClientTotalsAreIgnored() throws Exception {
        long temple = temple();
        long appam = item(temple, "Appam", "33.35", true);
        String body = orderBody("Lakshmi Nair", "9876543210", tomorrow(), "PAMBA",
                line(appam, 1) + "," + line(appam, 2)).replaceFirst("\\{", "{\"total\":1,");

        var reply = send("POST", temple, "/orders", body);

        assertThat(reply.status()).isEqualTo(201);
        assertThat(reply.body().at("/data/lines").size()).isEqualTo(1);
        assertThat(reply.body().at("/data/lines/0/quantity").asInt()).isEqualTo(3);
        assertThat(reply.raw()).contains("\"total\":100.05");
    }

    @Test
    void invalidOrdersNameTheFieldToFix() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        String line = line(id, 1);

        invalid(temple, orderBody(" ", "9876543210", tomorrow(), "PAMBA", line), "devoteeName");
        invalid(temple, orderBody("A\\u0000B", "9876543210", tomorrow(), "PAMBA", line), "devoteeName");
        invalid(temple, orderBody("Lakshmi", "12345", tomorrow(), "PAMBA", line), "phone");
        invalid(temple, orderBody("Lakshmi", "9876543210", "2020-01-01", "PAMBA", line), "collectionDate");
        invalid(temple, orderBody("Lakshmi", "9876543210", "9999-01-01", "PAMBA", line), "collectionDate");
        invalid(temple, orderBody("Lakshmi", "9876543210", tomorrow(), "PAMBA", ""), "lines");
        invalid(temple, orderBody("Lakshmi", "9876543210", tomorrow(), "PAMBA", "null"), "lines[0]");
        invalid(temple, orderBody("Lakshmi", "9876543210", tomorrow(), "PAMBA", line(id, 0)), "lines[0].quantity");
        failed(order(temple, "{\"itemId\":" + id + ",\"quantity\":1.5}"), 400, "INVALID_JSON", null);
        failed(send("POST", temple, "/orders", orderBody("Lakshmi", "9876543210", "tomorrow", "PAMBA", line)),
                400, "INVALID_JSON", null);
        failed(send("POST", temple, "/orders", orderBody("Lakshmi", "9876543210", tomorrow(), "NILAKKAL", line)),
                422, "COUNTER_NOT_AVAILABLE", "counterCode");
    }

    @Test
    void commonPhoneFormatsAreStoredTheSameWayAndTodayIsAllowed() throws Exception {
        long temple = temple();
        String line = line(item(temple, "Aravana", "100", true), 1);
        String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();

        for (String phone : List.of("+91 98765 43210", "09876543210", "919876543210", "98765-43210")) {
            var reply = send("POST", temple, "/orders", orderBody("Lakshmi", phone, today, "pamba", line));
            assertThat(reply.status()).isEqualTo(201);
            assertThat(reply.body().at("/data/phone").asText()).isEqualTo("+919876543210");
        }
    }

    @Test
    void missingRecordsReturn404WithinTheirTemple() throws Exception {
        long temple = temple();
        long other = temple();
        long id = item(temple, "Aravana", "100", true);
        long orderId = order(temple, line(id, 1)).body().at("/data/id").asLong();

        failed(send("GET", temple, "/orders/-1", null), 404, "NOT_FOUND", null);
        failed(send("GET", other, "/orders/" + orderId, null), 404, "NOT_FOUND", null);
        failed(send("PATCH", other, "/items/" + id, "{\"active\":false}"), 404, "NOT_FOUND", null);
        failed(send("GET", -1, "/items", null), 404, "NOT_FOUND", null);
        failed(order(-1, line(id, 1)), 404, "NOT_FOUND", null);
        failed(send("GET", temple, "/orders/abc", null), 400, "BAD_REQUEST", null);
    }

    @Test
    void itemsAreValidatedListedAndUniquePerTemple() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        long appam = item(temple, "Appam", "50", false);

        failed(send("POST", temple, "/items", itemBody("ARAVANA", "90", true)), 409, "ITEM_EXISTS", null);
        failed(send("PATCH", temple, "/items/" + appam, "{\"name\":\"aravana\"}"), 409, "ITEM_EXISTS", null);
        failed(send("POST", temple, "/items", itemBody(" ", "90", true)), 400, "VALIDATION_ERROR", "name");
        failed(send("POST", temple, "/items", itemBody("Ghee", "0", true)), 400, "VALIDATION_ERROR", "price");
        failed(send("POST", temple, "/items", itemBody("Ghee", "1.005", true)), 400, "VALIDATION_ERROR", "price");
        failed(send("PATCH", temple, "/items/" + id, "{\"name\":\" \"}"), 400, "VALIDATION_ERROR", "name");
        failed(send("PATCH", temple, "/items/" + id, "{}"), 400, "VALIDATION_ERROR", null);
        assertThat(send("PATCH", temple, "/items/" + id, "{\"active\":false}").status()).isEqualTo(200);

        var list = send("GET", temple, "/items", null).body().path("data");
        assertThat(list.size()).isEqualTo(2);
        assertThat(list.at("/0/name").asText()).isEqualTo("Aravana");
        assertThat(list.at("/0/active").asBoolean()).isFalse();
    }

    @Test
    void simultaneousDuplicateItemsCreateOneAndReturnConflicts() throws Exception {
        long temple = temple();
        Callable<Integer> create = () ->
                send("POST", temple, "/items", itemBody("Aravana", "100", true)).status();
        int created = 0;
        int conflicts = 0;
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var result : pool.invokeAll(List.of(create, create, create, create, create, create, create, create))) {
                if (result.get() == 201) {
                    created++;
                } else if (result.get() == 409) {
                    conflicts++;
                }
            }
        }
        assertThat(created).isEqualTo(1);
        assertThat(conflicts).isEqualTo(7);
    }

    private long temple() {
        String code = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long id = temples.save(new Temple(code, "Test temple")).getId();
        counters.save(new Counter(id, "PAMBA", "Pamba"));
        return id;
    }

    private long item(long temple, String name, String price, boolean active) throws Exception {
        var reply = send("POST", temple, "/items", itemBody(name, price, active));
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().at("/data/id").asLong();
    }

    private static String itemBody(String name, String price, boolean active) {
        return "{\"name\":\"%s\",\"price\":%s,\"active\":%s}".formatted(name, price, active);
    }

    private static String line(long itemId, int quantity) {
        return "{\"itemId\":%d,\"quantity\":%d}".formatted(itemId, quantity);
    }

    private static String orderBody(String name, String phone, String date, String counter, String lines) {
        return """
                {"devoteeName":"%s","phone":"%s","collectionDate":"%s","counterCode":"%s","lines":[%s]}"""
                .formatted(name, phone, date, counter, lines);
    }

    private Reply order(long temple, String lines) throws Exception {
        return send("POST", temple, "/orders",
                orderBody("Lakshmi Nair", "9876543210", tomorrow(), "PAMBA", lines));
    }

    private static String tomorrow() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1).toString();
    }

    private void invalid(long temple, String body, String field) throws Exception {
        failed(send("POST", temple, "/orders", body), 400, "VALIDATION_ERROR", field);
    }

    private static void failed(Reply reply, int status, String code, String field) {
        assertThat(reply.status()).isEqualTo(status);
        assertThat(reply.body().path("success").asBoolean(true)).isFalse();
        assertThat(reply.body().path("code").asText()).isEqualTo(code);
        assertThat(reply.body().path("message").asText().isBlank()).isFalse();
        assertThat(reply.body().path("requestId").asText().isBlank()).isFalse();
        if (field != null) {
            assertThat(reply.body().path("errors").has(field)).isTrue();
        }
    }

    private Reply send(String method, long temple, String path, String body) throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        var request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/temples/" + temple + path))
                .header("Content-Type", "application/json").method(method, publisher).build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body(), JSON.readTree(response.body()));
    }
}
