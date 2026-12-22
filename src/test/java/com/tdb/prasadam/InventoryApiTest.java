package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.tdb.prasadam.entity.Counter;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class InventoryApiTest extends ApiTestSupport {

    @Autowired
    TransactionTemplate tx;

    @Test
    void withFourOfFiveBookedTwoAreRejectedAndOneIsAccepted() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, tomorrow(), 5);
        assertThat(order(temple, line(id, 4)).status()).isEqualTo(201);

        var rejected = order(temple, line(id, 2));
        failed(rejected, 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
        assertThat(rejected.body().path("errors").path("lines[0].quantity").asText())
                .isEqualTo("Only 1 left for " + tomorrow());
        assertThat(order(temple, line(id, 1)).status()).isEqualTo(201);
        assertThat(order(temple, line(id, 1)).raw()).contains("Sold out for " + tomorrow());
        stock(temple, id, tomorrow(), 5, 0);
    }

    @Test
    void twentySimultaneousOrdersForFiveUnitsNeverOversell() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, tomorrow(), 5);

        var statuses = together(20, i -> order(temple, line(id, 1)).status());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(5L);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(15L);
        assertThat(orderedUnits(id)).isEqualTo(5L);
        stock(temple, id, tomorrow(), 5, 0);
    }

    @Test
    void itemLimitOfFiveWithFourOrderedRejectsTwoAndAcceptsOne() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 5);
        assertThat(order(temple, line(id, 4)).status()).isEqualTo(201);

        failed(order(temple, line(id, 2)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
        assertThat(order(temple, line(id, 1)).status()).isEqualTo(201);
        stock(temple, id, tomorrow(), 5, 0);
    }

    @Test
    void twentySimultaneousFirstOrdersAgainstAnItemLimitOfFiveSellExactlyFive() throws Exception {
        long temple = temple();
        counters.save(new Counter(temple, "SANNIDHANAM", "Sannidhanam"));
        long id = itemWithLimit(temple, 5);

        // Nothing has been ordered yet, so the requests also race to create the day's stock row.
        var statuses = together(20, i -> send("POST", temple, "/orders", orderBody("Lakshmi", "9876543210",
                tomorrow(), i % 2 == 0 ? "PAMBA" : "SANNIDHANAM", line(id, 1))).status());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(5L);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(15L);
        assertThat(orderedUnits(id)).isEqualTo(5L);
        stock(temple, id, tomorrow(), 5, 0);
    }

    @Test
    void theFirstOrderOfTheDayIsCheckedToo() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 5);

        var rejected = order(temple, line(id, 6));

        failed(rejected, 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
        assertThat(rejected.raw()).contains("Only 5 left for " + tomorrow());
        stock(temple, id, tomorrow(), 0, 5);
    }

    @Test
    void itemLimitAppliesToEachDateUnlessTheDateHasItsOwn() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 5);
        String festival = LocalDate.parse(tomorrow()).plusDays(1).toString();
        String quiet = LocalDate.parse(tomorrow()).plusDays(2).toString();
        limit(temple, id, festival, 8);
        limit(temple, id, quiet, 2);

        assertThat(order(temple, line(id, 5)).status()).isEqualTo(201);
        assertThat(orderFor(temple, festival, line(id, 8)).status()).isEqualTo(201);
        failed(orderFor(temple, quiet, line(id, 3)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");

        // Without its own limit the busy date falls back to 5, which 8 bookings already exceed.
        assertThat(send("DELETE", temple, limitPath(id, festival), null).status()).isEqualTo(200);
        stock(temple, id, festival, 8, 0);
        failed(orderFor(temple, festival, line(id, 1)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
    }

    @Test
    void loweringTheItemLimitKeepsOrdersAndStopsNewOnes() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 5);
        assertThat(order(temple, line(id, 4)).status()).isEqualTo(201);

        assertThat(send("PATCH", temple, "/items/" + id, "{\"dailyLimit\":3}").status()).isEqualTo(200);
        assertThat(order(temple, line(id, 1)).raw()).contains("Sold out for " + tomorrow());
        stock(temple, id, tomorrow(), 4, 0);

        var unlimited = send("DELETE", temple, "/items/" + id + "/daily-limit", null);
        assertThat(unlimited.status()).isEqualTo(200);
        assertThat(unlimited.body().at("/data/dailyLimit").isNull()).isTrue();
        assertThat(order(temple, line(id, 1)).status()).isEqualTo(201);
        assertThat(view(temple, id, tomorrow()).path("available").isNull()).isTrue();
    }

    @Test
    void itemLimitIsOptionalValidatedAndUntouchedByOtherChanges() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 0);
        assertThat(order(temple, line(id, 1)).raw()).contains("Sold out");

        for (String bad : List.of("-1", "1000001")) {
            failed(send("PATCH", temple, "/items/" + id, "{\"dailyLimit\":" + bad + "}"),
                    400, "VALIDATION_ERROR", "dailyLimit");
            failed(send("POST", temple, "/items", "{\"name\":\"Ghee\",\"price\":10,\"dailyLimit\":" + bad + "}"),
                    400, "VALIDATION_ERROR", "dailyLimit");
        }
        failed(send("PATCH", temple, "/items/" + id, "{\"dailyLimit\":2.5}"), 400, "INVALID_JSON", null);
        failed(send("DELETE", temple(), "/items/" + id + "/daily-limit", null), 404, "NOT_FOUND", null);

        var renamed = send("PATCH", temple, "/items/" + id, "{\"name\":\"Aravana tin\"}");
        assertThat(renamed.body().at("/data/dailyLimit").asInt(-1)).isEqualTo(0);
        var plain = send("POST", temple, "/items", itemBody("Ghee", "10", true));
        assertThat(plain.body().at("/data/dailyLimit").isNull()).isTrue();
    }

    @Test
    void aLimitThatCannotBeReadIsNeverSilentlyDropped() throws Exception {
        long temple = temple();
        long id = itemWithLimit(temple, 5);

        for (String wrong : List.of("\"daily_limit\":7", "\"dailylimit\":7", "\"dailyLimit\":\"\"",
                "\"dailyLimit\":\" \"", "\"dailyLimit\":2.5")) {
            String field = wrong.substring(1, wrong.indexOf(':') - 1);
            failed(send("POST", temple, "/items", "{\"name\":\"Ghee\",\"price\":10," + wrong + "}"),
                    400, "INVALID_JSON", field);
            failed(send("PATCH", temple, "/items/" + id, "{\"price\":110," + wrong + "}"),
                    400, "INVALID_JSON", field);
        }
        // In an edit null means unchanged, so it cannot lift a limit by accident either.
        assertThat(send("PATCH", temple, "/items/" + id, "{\"active\":true,\"dailyLimit\":null}").status())
                .isEqualTo(200);

        var items = send("GET", temple, "/items", null);
        assertThat(items.body().path("data").size()).isEqualTo(1);
        assertThat(items.raw()).contains("\"price\":100.00,\"dailyLimit\":5");
    }

    @Test
    void simultaneousOrdersListingItemsInOppositeOrderAllSucceed() throws Exception {
        long temple = temple();
        long first = item(temple, "Aravana", "100", true);
        long second = item(temple, "Appam", "50", true);

        var statuses = together(30, i -> order(temple, i % 2 == 0
                ? line(first, 1) + "," + line(second, 1)
                : line(second, 1) + "," + line(first, 1)).status());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(30L);
        assertThat(booked(temple, first, tomorrow())).isEqualTo(30L);
        assertThat(booked(temple, second, tomorrow())).isEqualTo(30L);
    }

    @Test
    void oneSoldOutItemRejectsTheWholeOrder() throws Exception {
        long temple = temple();
        long aravana = item(temple, "Aravana", "100", true);
        long appam = item(temple, "Appam", "50", true);
        limit(temple, aravana, tomorrow(), 10);
        limit(temple, appam, tomorrow(), 0);

        failed(order(temple, line(aravana, 2) + "," + line(appam, 1)), 409, "INSUFFICIENT_STOCK",
                "lines[1].quantity");

        stock(temple, aravana, tomorrow(), 0, 10);
        assertThat(orderedUnits(aravana)).isZero();
    }

    @Test
    void eachDateHasItsOwnStock() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        String later = LocalDate.parse(tomorrow()).plusDays(1).toString();
        limit(temple, id, tomorrow(), 1);
        limit(temple, id, later, 1);

        assertThat(order(temple, line(id, 1)).status()).isEqualTo(201);

        stock(temple, id, tomorrow(), 1, 0);
        stock(temple, id, later, 0, 1);
        assertThat(send("POST", temple, "/orders",
                orderBody("Lakshmi", "9876543210", later, "PAMBA", line(id, 1))).status()).isEqualTo(201);
    }

    @Test
    void repeatedLinesAreCheckedAgainstTheLimitTogether() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, tomorrow(), 3);

        failed(order(temple, line(id, 2) + "," + line(id, 2)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
        stock(temple, id, tomorrow(), 0, 3);
    }

    @Test
    void unlimitedDatesAreCountedAndLimitsCannotDropBelowBookings() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        assertThat(order(temple, line(id, 6)).status()).isEqualTo(201);
        var unlimited = view(temple, id, tomorrow());
        assertThat(unlimited.path("dailyLimit").isNull()).isTrue();
        assertThat(unlimited.path("available").isNull()).isTrue();
        assertThat(unlimited.path("booked").asLong()).isEqualTo(6L);

        failed(send("PUT", temple, limitPath(id, tomorrow()), "{\"dailyLimit\":5}"),
                409, "LIMIT_BELOW_BOOKED", null);
        limit(temple, id, tomorrow(), 6);
        failed(order(temple, line(id, 1)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");

        assertThat(send("DELETE", temple, limitPath(id, tomorrow()), null).status()).isEqualTo(200);
        assertThat(order(temple, line(id, 1)).status()).isEqualTo(201);
        assertThat(booked(temple, id, tomorrow())).isEqualTo(7L);
    }

    @Test
    void invalidStockRequestsAreRejected() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        String yesterday = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1).toString();

        failed(send("PUT", temple, limitPath(id, tomorrow()), "{}"), 400, "VALIDATION_ERROR", "dailyLimit");
        failed(send("PUT", temple, limitPath(id, tomorrow()), "{\"dailyLimit\":-1}"),
                400, "VALIDATION_ERROR", "dailyLimit");
        failed(send("PUT", temple, limitPath(id, yesterday), "{\"dailyLimit\":5}"), 400, "VALIDATION_ERROR", "date");
        failed(send("PUT", temple(), limitPath(id, tomorrow()), "{\"dailyLimit\":5}"), 404, "NOT_FOUND", null);
        failed(send("GET", temple, "/inventory?date=9999-01-01", null), 400, "VALIDATION_ERROR", "date");
        failed(send("GET", temple, "/inventory?date=soon", null), 400, "BAD_REQUEST", null);
        failed(send("GET", temple, "/inventory", null), 400, "BAD_REQUEST", null);
        failed(send("GET", -1, "/inventory?date=" + tomorrow(), null), 404, "NOT_FOUND", null);
    }

    @Test
    void anOrderStuckBehindALockedRowIsToldToRetryAndLeavesNothingBehind() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, tomorrow(), 5);

        tx.executeWithoutResult(status -> {
            jdbc.queryForList("select 1 from daily_stock where item_id = ? for update", id);
            try {
                failed(order(temple, line(id, 1)), 503, "BUSY", null);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });

        stock(temple, id, tomorrow(), 0, 5);
        assertThat(orderedUnits(id)).isZero();
    }

    @Test
    void ordersThatCannotGetADatabaseConnectionAreToldToRetry() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, tomorrow(), 100);

        // One locked row holds up every connection, so later orders wait for a connection instead.
        tx.executeWithoutResult(status -> {
            jdbc.queryForList("select 1 from daily_stock where item_id = ? for update", id);
            try {
                var statuses = together(40, i -> order(temple, line(id, 1)).status());
                assertThat(statuses.stream().filter(s -> s == 503).count()).isEqualTo(40L);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });

        stock(temple, id, tomorrow(), 0, 100);
    }

    private interface Attempt {
        int run(int index) throws Exception;
    }

    private static List<Integer> together(int count, Attempt attempt) throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(count)) {
            var futures = new ArrayList<Future<Integer>>();
            for (int i = 0; i < count; i++) {
                int index = i;
                Callable<Integer> task = () -> {
                    start.await();
                    return attempt.run(index);
                };
                futures.add(pool.submit(task));
            }
            start.countDown();
            var results = new ArrayList<Integer>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    private long itemWithLimit(long temple, int limit) throws Exception {
        var reply = send("POST", temple, "/items",
                "{\"name\":\"Aravana\",\"price\":100,\"dailyLimit\":" + limit + "}");
        assertThat(reply.status()).isEqualTo(201);
        assertThat(reply.body().at("/data/dailyLimit").asInt(-1)).isEqualTo(limit);
        return reply.body().at("/data/id").asLong();
    }

    private Reply orderFor(long temple, String date, String lines) throws Exception {
        return send("POST", temple, "/orders", orderBody("Lakshmi", "9876543210", date, "PAMBA", lines));
    }

    private static String limitPath(long item, String date) {
        return "/inventory/" + item + "/" + date + "/limit";
    }

    private void limit(long temple, long item, String date, int limit) throws Exception {
        assertThat(send("PUT", temple, limitPath(item, date), "{\"dailyLimit\":" + limit + "}").status())
                .isEqualTo(200);
    }

    private JsonNode view(long temple, long item, String date) throws Exception {
        for (var row : send("GET", temple, "/inventory?date=" + date, null).body().path("data")) {
            if (row.path("itemId").asLong() == item) {
                return row;
            }
        }
        throw new AssertionError("Item missing from the stock view");
    }

    private long booked(long temple, long item, String date) throws Exception {
        return view(temple, item, date).path("booked").asLong();
    }

    private void stock(long temple, long item, String date, long booked, long available) throws Exception {
        var row = view(temple, item, date);
        assertThat(row.path("booked").asLong()).isEqualTo(booked);
        assertThat(row.path("available").asLong(-1)).isEqualTo(available);
    }

    private Long orderedUnits(long item) {
        return jdbc.queryForObject(
                "select coalesce(sum(quantity), 0) from order_lines where item_id = ?", Long.class, item);
    }
}
