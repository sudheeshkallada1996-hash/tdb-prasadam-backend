package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ItemIdempotencyApiTest extends ApiTestSupport {
    private static final String KEY = "item-key-0001";

    @Test
    void aRetryWithTheSameKeyReturnsTheSameItem() throws Exception {
        long temple = temple();
        var first = keyedItem(temple, KEY, "Coconut Pudding", "75");
        var retry = keyedItem(temple, KEY, "Coconut Pudding", "75");

        assertThat(first.status()).isEqualTo(201);
        assertThat(retry.status()).isEqualTo(201);
        assertThat(retry.body().at("/data/id").asLong()).isEqualTo(first.body().at("/data/id").asLong());
        assertThat(items(temple, "Coconut Pudding")).isEqualTo(1L);
    }

    @Test
    void reusingAKeyForADifferentItemIsRejected() throws Exception {
        long temple = temple();
        keyedItem(temple, KEY, "Coconut Pudding", "75");

        var other = keyedItem(temple, KEY, "Banana Chips", "40");
        assertThat(other.status()).isEqualTo(422);
        assertThat(other.body().at("/code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(items(temple, "Banana Chips")).isZero();
    }

    @Test
    void aFailedCreateDoesNotUseItsKey() throws Exception {
        long temple = temple();
        item(temple, "Aravana", "100", true);

        var duplicate = keyedItem(temple, KEY, "Aravana", "100");
        assertThat(duplicate.status()).isEqualTo(409);

        var later = keyedItem(temple, KEY, "Coconut Pudding", "75");
        assertThat(later.status()).isEqualTo(201);
    }

    @Test
    void withoutAKeyADuplicateNameIsStillRefused() throws Exception {
        long temple = temple();
        item(temple, "Coconut Pudding", "75", true);

        var again = send("POST", temple, "/items", itemBody("Coconut Pudding", "75", true));
        assertThat(again.status()).isEqualTo(409);
    }

    @Test
    void aMalformedKeyIsRejected() throws Exception {
        long temple = temple();
        var reply = send("POST", temple, "/items", itemBody("Coconut Pudding", "75", true),
                Map.of("Idempotency-Key", "short"));
        assertThat(reply.status()).isEqualTo(400);
        assertThat(items(temple, "Coconut Pudding")).isZero();
    }

    private ApiTestSupport.Reply keyedItem(long temple, String key, String name, String price) throws Exception {
        return send("POST", temple, "/items", itemBody(name, price, true), Map.of("Idempotency-Key", key));
    }

    private long items(long temple, String name) {
        return jdbc.queryForObject(
                "select count(*) from items where temple_id = ? and name = ?", Long.class, temple, name);
    }
}
