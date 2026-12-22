package com.tdb.prasadam.dto.response;

/** Send the access token as {@code Authorization: Bearer <token>}. Each refresh token works once. */
public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds, String refreshToken,
                            AccountResponse account) {}
