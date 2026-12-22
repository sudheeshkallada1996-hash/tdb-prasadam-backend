package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class ItemsAndOrdersApiTest extends ApiTestSupport {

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
                .isZero();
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
        failed(order(temple, "{\"itemId\":" + id + ",\"quantity\":1.5}"),
                400, "INVALID_JSON", "lines[0].quantity");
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
    void namesNeedAVisibleCharacterInAnyScript() throws Exception {
        long temple = temple();
        long id = item(temple, "\u0D05\u0D30\u0D35\u0D23", "100", true);

        for (String blank : List.of("\\u3000", "\\u00a0", "\\u200b", "\\ud800", "...")) {
            invalid(temple, orderBody(blank, "9876543210", tomorrow(), "PAMBA", line(id, 1)), "devoteeName");
            failed(send("POST", temple, "/items", itemBody(blank, "90", true)), 400, "VALIDATION_ERROR", "name");
            failed(send("PATCH", temple, "/items/" + id, "{\"name\":\"" + blank + "\"}"),
                    400, "VALIDATION_ERROR", "name");
        }
        assertThat(send("POST", temple, "/orders", orderBody("\u0D32\u0D15\u0D4D\u0D37\u0D4D\u0D2E\u0D3F",
                "9876543210", tomorrow(), "PAMBA", line(id, 1))).status()).isEqualTo(201);
    }

    @Test
    void errorsStayJsonWhenTheCallerAsksForAnotherFormat() throws Exception {
        var valid = getAsXml(temple());
        var missing = getAsXml(-1);

        assertThat(valid.statusCode()).isEqualTo(406);
        assertThat(valid.body()).contains("\"code\":\"NOT_ACCEPTABLE\"");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.body()).contains("\"code\":\"NOT_FOUND\"");
    }

    private HttpResponse<String> getAsXml(long temple) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/temples/" + temple + "/items"))
                .header("Accept", "application/xml")
                .header("Authorization", "Bearer " + adminToken)
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void unreadableBodiesSayWhetherAFieldOrTheJsonIsWrong() throws Exception {
        long temple = temple();

        var wrongField = send("POST", temple, "/items", "{\"name\":\"Ghee\",\"price\":10,\"daily_limit\":9}");
        failed(wrongField, 400, "INVALID_JSON", "daily_limit");
        assertThat(wrongField.body().path("message").asText()).isEqualTo("The request body could not be read");

        for (String broken : List.of("", "{\"name\":")) {
            var reply = send("POST", temple, "/items", broken);
            failed(reply, 400, "INVALID_JSON", null);
            assertThat(reply.body().path("message").asText()).isEqualTo("Missing or invalid JSON body");
            assertThat(reply.body().path("errors").size()).isEqualTo(0);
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
        // Nobody has a role at a temple that does not exist, so another person's phone is refused first.
        failed(order(-1, line(id, 1)), 403, "FORBIDDEN", "phone");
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
}
