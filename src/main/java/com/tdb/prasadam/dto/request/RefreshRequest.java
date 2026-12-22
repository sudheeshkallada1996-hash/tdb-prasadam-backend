package com.tdb.prasadam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(
        @NotBlank(message = "Refresh token is required")
        @Size(max = 100, message = "Refresh token is too long")
        String refreshToken) {}
