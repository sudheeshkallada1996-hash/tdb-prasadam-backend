package com.tdb.prasadam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** No format rules beyond size, so a refusal never hints at what a real username looks like. */
public record LoginRequest(
        @NotBlank(message = "Username is required")
        @Size(max = 32, message = "Username is too long")
        String username,

        @NotBlank(message = "Password is required")
        @Size(max = 72, message = "Password is too long")
        String password) {}
