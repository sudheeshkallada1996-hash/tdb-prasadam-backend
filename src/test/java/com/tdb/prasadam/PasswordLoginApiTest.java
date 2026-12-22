package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PasswordLoginApiTest extends ApiTestSupport {
    private static final String PASSWORD = "Devotee-pass1";

    @Test
    void aRegisteredDevoteeSignsInWithUsernameAndPassword() throws Exception {
        String username = username();
        assertThat(register(randomPhone(), username, PASSWORD).status()).isEqualTo(200);

        var signedIn = login(username.toUpperCase(), PASSWORD);
        assertThat(signedIn.status()).isEqualTo(200);
        assertThat(signedIn.body().at("/data/account/roles").size()).isZero();
        assertThat(signedIn.raw()).doesNotContain(PASSWORD);

        failed(login(username, "not-the-password"), 401, "LOGIN_FAILED", null);
        failed(login(username(), PASSWORD), 401, "LOGIN_FAILED", null);
    }

    @Test
    void fiveWrongPasswordsLockTheLogin() throws Exception {
        String username = username();
        register(randomPhone(), username, PASSWORD);
        for (int i = 0; i < 5; i++) {
            failed(login(username, "not-the-password"), 401, "LOGIN_FAILED", null);
        }

        failed(login(username, PASSWORD), 401, "LOGIN_FAILED", null);
    }

    @Test
    void oneLoginPerMobileAndOneMobilePerUsername() throws Exception {
        String phone = randomPhone();
        String username = username();
        register(phone, username, PASSWORD);

        failed(register(phone, username(), PASSWORD), 409, "LOGIN_EXISTS", null);
        failed(register(randomPhone(), username, PASSWORD), 409, "USERNAME_TAKEN", null);
    }

    @Test
    void anAdminCreatesAStaffLoginOnlyForANewMobile() throws Exception {
        long temple = temple();
        String username = username();

        var granted = send("POST", temple, "/staff", staff(randomPhone(), username));
        assertThat(granted.status()).isEqualTo(201);
        assertThat(temples(login(username, PASSWORD)).toString()).contains("ORDER_CANCEL");

        // Otherwise one temple's admin could set a password on someone else's account and sign in as them.
        String known = randomPhone();
        register(known, username(), PASSWORD);
        failed(send("POST", temple, "/staff", staff(known, username())), 409, "PHONE_ALREADY_KNOWN", null);
        failed(send("POST", temple, "/staff",
                "{\"phone\":\"%s\",\"role\":\"MANAGER\",\"username\":\"%s\"}".formatted(randomPhone(), username())),
                400, "VALIDATION_ERROR", null);
    }

    @Test
    void anOrdinaryUserHasNoPermissionsAtAnyTemple() throws Exception {
        temple();
        String username = username();
        register(randomPhone(), username, PASSWORD);

        for (var temple : temples(login(username, PASSWORD))) {
            assertThat(temple.path("permissions").size()).isZero();
        }
    }

    private com.fasterxml.jackson.databind.JsonNode temples(Reply signedIn) throws Exception {
        String token = signedIn.body().at("/data/accessToken").asText();
        return call("GET", "/api/v1/temples", null, Map.of("Authorization", "Bearer " + token)).body().path("data");
    }

    private Reply register(String phone, String username, String password) throws Exception {
        post("/otp/request", "{\"phone\":\"%s\"}".formatted(phone));
        return post("/register", "{\"phone\":\"%s\",\"code\":\"123456\",\"username\":\"%s\",\"password\":\"%s\"}"
                .formatted(phone, username, password));
    }

    private Reply login(String username, String password) throws Exception {
        return post("/login", "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    private Reply post(String path, String body) throws Exception {
        return call("POST", "/api/v1/auth" + path, body, Map.of());
    }

    private static String staff(String phone, String username) {
        return "{\"phone\":\"%s\",\"role\":\"COUNTER_STAFF\",\"username\":\"%s\",\"password\":\"%s\"}"
                .formatted(phone, username, PASSWORD);
    }

    private static String username() {
        return "u" + UUID.randomUUID().toString().substring(0, 12);
    }
}
