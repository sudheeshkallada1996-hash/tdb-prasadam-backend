package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthApiTest extends ApiTestSupport {
    private static final String CODE = "123456";

    @Test
    void aFirstSignInCreatesADevoteeWithNoRoles() throws Exception {
        String phone = randomPhone();

        var requested = post("/otp/request", "{\"phone\":\"%s\"}".formatted(phone));
        assertThat(requested.status()).isEqualTo(200);
        assertThat(requested.body().at("/data/expiresInSeconds").asLong()).isEqualTo(300);
        assertThat(requested.raw()).doesNotContain(CODE);

        var signedIn = verify(phone, CODE);
        assertThat(signedIn.status()).isEqualTo(200);
        assertThat(signedIn.body().at("/data/tokenType").asText()).isEqualTo("Bearer");
        assertThat(signedIn.body().at("/data/account/roles").size()).isZero();

        var me = me(signedIn.body().at("/data/accessToken").asText());
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().at("/data/phone").asText()).isEqualTo(phone);
    }

    @Test
    void aCodeWorksOnce() throws Exception {
        String phone = randomPhone();
        signIn(phone);

        failed(verify(phone, CODE), 401, "OTP_INVALID", null);
    }

    @Test
    void fiveWrongTriesEndTheCode() throws Exception {
        String phone = randomPhone();
        post("/otp/request", "{\"phone\":\"%s\"}".formatted(phone));
        for (int i = 0; i < 5; i++) {
            failed(verify(phone, "000000"), 401, "OTP_INVALID", null);
        }

        failed(verify(phone, CODE), 401, "OTP_INVALID", null);
    }

    @Test
    void aPhoneCanAskForOnlyFiveCodesAnHour() throws Exception {
        String body = "{\"phone\":\"%s\"}".formatted(randomPhone());
        for (int i = 0; i < 5; i++) {
            assertThat(post("/otp/request", body).status()).isEqualTo(200);
        }

        failed(post("/otp/request", body), 429, "OTP_LIMIT_REACHED", null);
    }

    @Test
    void aRefreshTokenWorksOnceAndUsingItAgainEndsTheSession() throws Exception {
        String first = signIn(randomPhone()).body().at("/data/refreshToken").asText();

        var renewed = refresh(first);
        assertThat(renewed.status()).isEqualTo(200);
        String second = renewed.body().at("/data/refreshToken").asText();
        assertThat(second).isNotEqualTo(first);

        failed(refresh(first), 401, "SESSION_EXPIRED", null);
        failed(refresh(second), 401, "SESSION_EXPIRED", null);
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        String token = signIn(randomPhone()).body().at("/data/refreshToken").asText();

        assertThat(post("/logout", "{\"refreshToken\":\"%s\"}".formatted(token)).status()).isEqualTo(204);

        failed(refresh(token), 401, "SESSION_EXPIRED", null);
    }

    @Test
    void alteredAndMissingTokensAreRefused() throws Exception {
        String token = signIn(randomPhone()).body().at("/data/accessToken").asText();
        int middleOfSignature = token.lastIndexOf('.') + 10;
        char changed = token.charAt(middleOfSignature) == 'A' ? 'B' : 'A';
        String altered = token.substring(0, middleOfSignature) + changed + token.substring(middleOfSignature + 1);

        failed(me(altered), 401, "UNAUTHENTICATED", null);
        failed(me("not-a-token"), 401, "UNAUTHENTICATED", null);
        failed(call("GET", "/api/v1/auth/me", null, Map.of()), 401, "UNAUTHENTICATED", null);
    }

    @Test
    void aStaleTokenDoesNotBlockSigningInAgain() throws Exception {
        var reply = call("POST", "/api/v1/auth/otp/request", "{\"phone\":\"%s\"}".formatted(randomPhone()),
                Map.of("Authorization", "Bearer expired-or-broken"));

        assertThat(reply.status()).isEqualTo(200);
    }

    @Test
    void aDisabledAccountIsRefusedAtOnce() throws Exception {
        String phone = randomPhone();
        String token = signIn(phone).body().at("/data/accessToken").asText();

        jdbc.update("update accounts set active = false where phone = ?", phone);

        failed(me(token), 401, "UNAUTHENTICATED", null);
    }

    private Reply signIn(String phone) throws Exception {
        assertThat(post("/otp/request", "{\"phone\":\"%s\"}".formatted(phone)).status()).isEqualTo(200);
        var reply = verify(phone, CODE);
        assertThat(reply.status()).isEqualTo(200);
        return reply;
    }

    private Reply verify(String phone, String code) throws Exception {
        return post("/otp/verify", "{\"phone\":\"%s\",\"code\":\"%s\"}".formatted(phone, code));
    }

    private Reply refresh(String token) throws Exception {
        return post("/refresh", "{\"refreshToken\":\"%s\"}".formatted(token));
    }

    private Reply me(String token) throws Exception {
        return call("GET", "/api/v1/auth/me", null, Map.of("Authorization", "Bearer " + token));
    }

    private Reply post(String path, String body) throws Exception {
        return call("POST", "/api/v1/auth" + path, body, Map.of());
    }
}
