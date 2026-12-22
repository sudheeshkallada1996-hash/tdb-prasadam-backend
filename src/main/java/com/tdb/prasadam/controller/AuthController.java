package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.LoginRequest;
import com.tdb.prasadam.dto.request.OtpRequest;
import com.tdb.prasadam.dto.request.OtpVerifyRequest;
import com.tdb.prasadam.dto.request.RefreshRequest;
import com.tdb.prasadam.dto.request.RegisterRequest;
import com.tdb.prasadam.dto.response.AccountResponse;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.OtpSentResponse;
import com.tdb.prasadam.dto.response.TokenResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.security.CurrentUser;
import com.tdb.prasadam.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/otp/request")
    @Operation(summary = "Step 1 of sign-in: ask for a one-time code for a phone number")
    public ApiResponse<OtpSentResponse> requestOtp(@RequestBody @Valid OtpRequest request,
                                                   @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.requestOtp(request.phone()), requestId);
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Step 2 of sign-in: exchange the code for an access token and a refresh token")
    public ApiResponse<TokenResponse> verifyOtp(@RequestBody @Valid OtpVerifyRequest request,
                                                @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.verifyOtp(request.phone(), request.code()), requestId);
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with a username and password")
    public ApiResponse<TokenResponse> login(@RequestBody @Valid LoginRequest request,
                                            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.login(request.username(), request.password()), requestId);
    }

    @PostMapping("/register")
    @Operation(summary = "Create your own login. Ask for a code first with /otp/request")
    public ApiResponse<TokenResponse> register(@RequestBody @Valid RegisterRequest request,
                                               @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.register(request), requestId);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Get a new access token. The refresh token sent is replaced and cannot be used again")
    public ApiResponse<TokenResponse> refresh(@RequestBody @Valid RefreshRequest request,
                                              @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()), requestId);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "End the session. An access token already issued works until it expires")
    public void logout(@RequestBody @Valid RefreshRequest request) {
        authService.logout(request.refreshToken());
    }

    @GetMapping("/me")
    @Operation(summary = "Show the signed-in account and its staff roles")
    public ApiResponse<AccountResponse> me(@AuthenticationPrincipal CurrentUser user,
                                           @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(authService.account(user.accountId()), requestId);
    }
}
