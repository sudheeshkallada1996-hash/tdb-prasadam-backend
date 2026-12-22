package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.RegisterRequest;
import com.tdb.prasadam.dto.response.AccountResponse;
import com.tdb.prasadam.dto.response.OtpSentResponse;
import com.tdb.prasadam.dto.response.TokenResponse;

public interface AuthService {
    OtpSentResponse requestOtp(String phone);

    /** Creates the account on first sign-in. A new account is a devotee with no staff role. */
    TokenResponse verifyOtp(String phone, String code);

    /** Refusals look the same whether the username or the password was wrong. */
    TokenResponse login(String username, String password);

    /** A person sets their own login, proving the phone is theirs with a one-time code. */
    TokenResponse register(RegisterRequest request);

    /** Refused if the username is taken or the account already has a login. */
    void createLogin(Long accountId, String username, String password);

    TokenResponse refresh(String refreshToken);

    void logout(String refreshToken);

    AccountResponse account(Long accountId);
}
