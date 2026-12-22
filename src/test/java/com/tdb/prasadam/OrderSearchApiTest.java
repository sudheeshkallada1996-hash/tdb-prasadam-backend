package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderSearchApiTest extends ApiTestSupport {
    private static final String LAKSHMI = "9876543210";
    private static final String RAVI = "9876543211";

    @Test
    void phoneSearchReturnsOnlyThatDevoteesOrdersAtThisTemple() throws Exception {
        long temple = temple();
        long item = item(temple, "Aravana", "100", true);
        long first = place(temple, item, LAKSHMI, tomorrow());
        place(temple, item, RAVI, tomorrow());
        long second = place(temple, item, LAKSHMI, tomorrow());
        long other = temple();
        place(other, item(other, "Aravana", "100", true), LAKSHMI, tomorrow());

        for (String phone : List.of("9876543210", "+919876543210", "%2B919876543210", "098765-43210",
                "+91%2098765%2043210")) {
            assertThat(ids(search(temple, "phone=" + phone))).isEqualTo(List.of(second, first));
        }
        assertThat(ids(search(temple, "phone=9000000000"))).isEmpty();
    }

    @Test
    void resultsShowWhatCounterStaffNeed() throws Exception {
        long temple = temple();
        long id = place(temple, item(temple, "Aravana", "100", true), LAKSHMI, tomorrow());

        var reply = search(temple, "phone=" + LAKSHMI);

        var order = reply.body().at("/data/items/0");
        assertThat(order.path("id").asLong()).isEqualTo(id);
        assertThat(order.path("devoteeName").asText()).isEqualTo("Devotee");
        assertThat(order.path("phone").asText()).isEqualTo("+919876543210");
        assertThat(order.path("collectionDate").asText()).isEqualTo(tomorrow());
        assertThat(order.path("counterCode").asText()).isEqualTo("PAMBA");
        assertThat(order.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(order.path("placedAt").asText()).contains("Z");
        assertThat(reply.raw()).contains("\"total\":100.00");
    }

    @Test
    void dateStatusAndPhoneFiltersCombine() throws Exception {
        long temple = temple();
        long item = item(temple, "Aravana", "100", true);
        String later = LocalDate.parse(tomorrow()).plusDays(1).toString();
        long confirmed = place(temple, item, LAKSHMI, tomorrow());
        long collected = place(temple, item, LAKSHMI, tomorrow());
        long laterCollected = place(temple, item, LAKSHMI, later);
        long raviCollected = place(temple, item, RAVI, tomorrow());
        for (long id : new long[]{collected, laterCollected, raviCollected}) {
            jdbc.update("update orders set status = 'COLLECTED' where id = ?", id);
        }

        assertThat(ids(search(temple, ""))).isEqualTo(List.of(raviCollected, laterCollected, collected, confirmed));
        assertThat(ids(search(temple, "collectionDate=" + tomorrow())))
                .isEqualTo(List.of(raviCollected, collected, confirmed));
        assertThat(ids(search(temple, "status=COLLECTED")))
                .isEqualTo(List.of(raviCollected, laterCollected, collected));
        assertThat(ids(search(temple, "status=COLLECTED&collectionDate=" + tomorrow())))
                .isEqualTo(List.of(raviCollected, collected));
        assertThat(ids(search(temple, "status=COLLECTED&phone=" + LAKSHMI + "&collectionDate=" + tomorrow())))
                .isEqualTo(List.of(collected));
        assertThat(ids(search(temple, "status=CANCELLED"))).isEmpty();
    }

    @Test
    void pagesCoverEveryOrderOnceEvenWithEqualTimestamps() throws Exception {
        long temple = temple();
        List<Long> expected = placeMany(temple, 7);
        jdbc.update("update orders set created_at = '2026-01-01T00:00:00Z' where temple_id = ?", temple);

        var seen = new ArrayList<Long>();
        for (int page = 1; page <= 3; page++) {
            var reply = search(temple, "size=3&page=" + page);
            seen.addAll(ids(reply));
            assertThat(reply.body().at("/data/page").asInt()).isEqualTo(page);
            assertThat(reply.body().at("/data/hasNext").asBoolean()).isEqualTo(page < 3);
        }

        assertThat(seen).isEqualTo(expected);
        assertThat(ids(search(temple, "size=3&page=4"))).isEmpty();
    }

    @Test
    void anExactlyFullLastPageHasNoNextPage() throws Exception {
        long temple = temple();
        placeMany(temple, 4);

        assertThat(search(temple, "size=2&page=2").body().at("/data/hasNext").asBoolean(true)).isFalse();
    }

    @Test
    void newOrdersBetweenPagesCauseNoRepeatsOrGaps() throws Exception {
        long temple = temple();
        List<Long> expected = placeMany(temple, 4);
        var first = search(temple, "size=2");

        placeMany(temple, 3);
        var second = next(temple, "size=2", first);

        var seen = new ArrayList<>(ids(first));
        seen.addAll(ids(second));
        assertThat(seen).isEqualTo(expected);
        assertThat(second.body().at("/data/hasNext").asBoolean(true)).isFalse();
        assertThat(second.body().at("/data/nextBeforeId").isNull()).isTrue();
    }

    @Test
    void collectingAnOrderBetweenPagesDoesNotSkipTheNextOne() throws Exception {
        long temple = temple();
        List<Long> expected = placeMany(temple, 4);
        String query = "size=2&status=CONFIRMED";
        var first = search(temple, query);

        jdbc.update("update orders set status = 'COLLECTED' where id = ?", expected.get(0));

        assertThat(ids(next(temple, query, first))).isEqualTo(expected.subList(2, 4));
    }

    @Test
    void invalidSearchesNameTheParameterToFix() throws Exception {
        long temple = temple();

        for (String[] bad : new String[][]{{"phone", "12345"}, {"phone", ""}, {"page", "0"}, {"page", "x"},
                {"size", "0"}, {"size", "101"}, {"status", "LOST"}, {"collectionDate", "soon"}, {"beforeId", "0"},
                {"collectionDate", "%2B999999999-01-01"}, {"collectionDate", "1999-12-31"}}) {
            var reply = search(temple, bad[0] + "=" + bad[1]);
            failed(reply, 400, "VALIDATION_ERROR", bad[0]);
            assertThat(reply.raw().contains("Exception")).isFalse();
        }
        failed(search(temple, "page=2&beforeId=5"), 400, "VALIDATION_ERROR", "beforeId");
        failed(search(-1, ""), 404, "NOT_FOUND", null);
    }

    private Reply search(long temple, String query) throws Exception {
        return send("GET", temple, "/orders?" + query, null);
    }

    private Reply next(long temple, String query, Reply previous) throws Exception {
        return search(temple, query + "&beforeId=" + previous.body().at("/data/nextBeforeId").asLong());
    }

    private long place(long temple, long item, String phone, String date) throws Exception {
        var reply = send("POST", temple, "/orders", orderBody("Devotee", phone, date, "PAMBA", line(item, 1)));
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().at("/data/id").asLong();
    }

    /** Returns the new order IDs, newest first. */
    private List<Long> placeMany(long temple, int count) throws Exception {
        long item = item(temple, "Item " + System.nanoTime(), "100", true);
        var ids = new ArrayList<Long>();
        for (int i = 0; i < count; i++) {
            ids.add(0, place(temple, item, LAKSHMI, tomorrow()));
        }
        return ids;
    }

    private static List<Long> ids(Reply reply) {
        assertThat(reply.status()).isEqualTo(200);
        var ids = new ArrayList<Long>();
        reply.body().at("/data/items").forEach(order -> ids.add(order.path("id").asLong()));
        return ids;
    }
}
