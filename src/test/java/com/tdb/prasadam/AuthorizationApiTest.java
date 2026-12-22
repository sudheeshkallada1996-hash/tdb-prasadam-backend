package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import com.tdb.prasadam.entity.StaffRole;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuthorizationApiTest extends ApiTestSupport {

    @ParameterizedTest(name = "{0}")
    @CsvSource(nullValues = "DEVOTEE", textBlock = """
            # role,        items, book for others, see all, cancel, report, staff
            DEVOTEE,       false, false,           false,   false,  false,  false
            COUNTER_STAFF, false, true,            true,    true,   false,  false
            MANAGER,       true,  true,            true,    true,   true,   false
            FINANCE,       false, false,           true,    false,  true,   false
            ADMIN,         true,  true,            true,    true,   true,   true
            """)
    void eachRoleCanDoItsOwnJobsOnly(StaffRole role, boolean items, boolean book, boolean seeAll,
                                     boolean cancel, boolean report, boolean staff) throws Exception {
        long temple = temple();
        long item = item(temple, "Aravana", "100", true);
        long orderId = order(temple, line(item, 1)).body().at("/data/id").asLong();
        String token = tokenFor(temple, role, randomPhone());

        allowed(items, 201, as(token, "POST", temple, "/items", itemBody("Appam", "50", true)));
        allowed(items, 200, as(token, "PATCH", temple, "/items/" + item, "{\"price\":110}"));
        allowed(items, 200, as(token, "PUT", temple,
                "/inventory/%d/%s/limit".formatted(item, tomorrow()), "{\"dailyLimit\":50}"));
        allowed(book, 201, as(token, "POST", temple, "/orders",
                orderBody("Walk In", "9876543210", tomorrow(), "PAMBA", line(item, 1))));
        assertThat(as(token, "GET", temple, "/orders/" + orderId, null).status()).isEqualTo(seeAll ? 200 : 404);
        allowed(cancel, 200, as(token, "POST", temple, "/orders/" + orderId + "/cancel", null));
        allowed(report, 200, as(token, "GET", temple, "/reports/collection?date=" + tomorrow(), null));
        allowed(staff, 200, as(token, "GET", temple, "/staff", null));
        assertThat(as(token, "GET", temple, "/items", null).status()).isEqualTo(200);
        assertThat(as(token, "GET", temple, "/inventory?date=" + tomorrow(), null).status()).isEqualTo(200);
    }

    @Test
    void aDevoteeBooksAndSeesOnlyTheirOwnOrders() throws Exception {
        long temple = temple();
        long item = item(temple, "Aravana", "100", true);
        long someoneElses = order(temple, line(item, 1)).body().at("/data/id").asLong();
        String phone = randomPhone();
        String token = tokenFor(temple, null, phone);

        var own = as(token, "POST", temple, "/orders",
                orderBody("Devotee", phone, tomorrow(), "PAMBA", line(item, 1)));
        assertThat(own.status()).isEqualTo(201);
        failed(as(token, "POST", temple, "/orders",
                orderBody("Devotee", "9876543210", tomorrow(), "PAMBA", line(item, 1))), 403, "FORBIDDEN", "phone");

        var found = as(token, "GET", temple, "/orders", null);
        assertThat(found.body().at("/data/items").size()).isEqualTo(1);
        failed(as(token, "GET", temple, "/orders?phone=9876543210", null), 403, "FORBIDDEN", "phone");
        failed(as(token, "GET", temple, "/orders/" + someoneElses, null), 404, "NOT_FOUND", null);
        assertThat(as(token, "GET", temple, "/orders/" + own.body().at("/data/id").asLong(), null).status())
                .isEqualTo(200);
    }

    @Test
    void aRoleAtOneTempleGivesNothingAtAnother() throws Exception {
        long first = temple();
        long second = temple();
        String manager = tokenFor(first, StaffRole.MANAGER, randomPhone());

        assertThat(as(manager, "POST", first, "/items", itemBody("Aravana", "100", true)).status()).isEqualTo(201);
        failed(as(manager, "POST", second, "/items", itemBody("Aravana", "100", true)), 403, "FORBIDDEN", null);
    }

    @Test
    void anAdminGivesAndRemovesARoleWithImmediateEffect() throws Exception {
        long temple = temple();
        String phone = randomPhone();
        String person = tokenFor(temple, null, phone);
        String grant = "{\"phone\":\"%s\",\"role\":\"MANAGER\"}".formatted(phone);

        var granted = send("POST", temple, "/staff", grant);
        assertThat(granted.status()).isEqualTo(201);
        long assignment = granted.body().at("/data/id").asLong();
        var again = send("POST", temple, "/staff", grant);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.body().at("/data/id").asLong()).isEqualTo(assignment);
        assertThat(as(person, "POST", temple, "/items", itemBody("Aravana", "100", true)).status()).isEqualTo(201);

        assertThat(send("DELETE", temple, "/staff/" + assignment, null).status()).isEqualTo(204);

        failed(as(person, "POST", temple, "/items", itemBody("Appam", "50", true)), 403, "FORBIDDEN", null);
    }

    @Test
    void theLastAdminCannotBeRemoved() throws Exception {
        long temple = temple();
        long assignment = send("GET", temple, "/staff", null).body().at("/data/0/id").asLong();

        failed(send("DELETE", temple, "/staff/" + assignment, null), 409, "LAST_ADMIN", null);
    }

    private Reply as(String token, String method, long temple, String path, String body) throws Exception {
        return send(method, temple, path, body, Map.of("Authorization", "Bearer " + token,
                "Idempotency-Key", UUID.randomUUID().toString()));
    }

    private static void allowed(boolean expected, int success, Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isEqualTo(expected ? success : 403);
    }
}
