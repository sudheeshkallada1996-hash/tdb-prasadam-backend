package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.config.AuthProperties;
import com.tdb.prasadam.dto.request.RegisterRequest;
import com.tdb.prasadam.dto.response.AccountResponse;
import com.tdb.prasadam.dto.response.OtpSentResponse;
import com.tdb.prasadam.dto.response.TokenResponse;
import com.tdb.prasadam.entity.Account;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.repository.AccountRepository;
import com.tdb.prasadam.repository.CredentialRepository;
import com.tdb.prasadam.repository.IdempotencyLocks;
import com.tdb.prasadam.repository.OtpChallengeRepository;
import com.tdb.prasadam.repository.RefreshSessionRepository;
import com.tdb.prasadam.repository.RoleAssignmentRepository;
import com.tdb.prasadam.security.AccessTokens;
import com.tdb.prasadam.service.AuthService;
import com.tdb.prasadam.util.PhoneNumbers;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Password and one-time code sign-in. Phone numbers, passwords, codes and tokens are never logged. */
@Service
public class AuthServiceImpl implements AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final Duration LOGIN_LOCK = Duration.ofMinutes(15);

    private final PasswordEncoder passwords = new BCryptPasswordEncoder();
    /** Checked when there is no login to try, so that case takes as long as a wrong password. */
    private final String noLoginHash = passwords.encode("no-such-login");
    private final CredentialRepository credentials;
    private final OtpChallengeRepository challenges;
    private final RefreshSessionRepository sessions;
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final IdempotencyLocks locks;
    private final AccessTokens accessTokens;
    private final AuthProperties auth;
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public AuthServiceImpl(CredentialRepository credentials, OtpChallengeRepository challenges, RefreshSessionRepository sessions,
                           AccountRepository accounts, RoleAssignmentRepository roles, IdempotencyLocks locks,
                           AccessTokens accessTokens, AuthProperties auth, SecretKey jwtKey) {
        this.credentials = credentials;
        this.challenges = challenges;
        this.sessions = sessions;
        this.accounts = accounts;
        this.roles = roles;
        this.locks = locks;
        this.accessTokens = accessTokens;
        this.auth = auth;
        this.key = jwtKey;
    }

    @Override
    @Transactional
    public OtpSentResponse requestOtp(String rawPhone) {
        String code = codeToSend();
        String phone = PhoneNumbers.normalise(rawPhone);
        // Requests for one phone wait for each other, so the limits below cannot be passed together.
        locks.acquire("otp:" + phone);
        Instant now = Instant.now();
        var sent = challenges.sentSince(phone, now.minus(Duration.ofHours(1)));
        if (sent.latest() != null && sent.latest().plus(auth.otp().resendAfter()).isAfter(now)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "OTP_TOO_SOON",
                    "Wait a moment before asking for another code");
        }
        if (sent.count() >= auth.otp().maxPerHour()) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "OTP_LIMIT_REACHED",
                    "Too many codes were requested. Try again later");
        }
        challenges.supersedeOpen(phone, now);
        challenges.insert(phone, hash(phone, code), now, now.plus(auth.otp().ttl()));
        log.info("sign-in code created");
        return new OtpSentResponse(auth.otp().ttl().toSeconds());
    }

    /** A wrong code throws, but the try it used must still be saved. */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse verifyOtp(String rawPhone, String code) {
        String phone = PhoneNumbers.normalise(rawPhone);
        Instant now = Instant.now();
        consume(checkCode(phone, code, now), now);
        accounts.insertIfMissing(phone, "sign-in");
        return startSession(accounts.findByPhone(phone).orElseThrow(), now);
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse register(RegisterRequest request) {
        String phone = PhoneNumbers.normalise(request.phone());
        Instant now = Instant.now();
        UUID challenge = checkCode(phone, request.code(), now);
        // Checked before the code is used up, so another username can be tried with the same code.
        requireFreeUsername(request.username());
        consume(challenge, now);
        accounts.insertIfMissing(phone, "register");
        Account account = accounts.findByPhone(phone).orElseThrow();
        createLogin(account.getId(), request.username(), request.password());
        return startSession(account, now);
    }

    /** Not one transaction: a wrong try must stay counted, and no connection is held while hashing. */
    @Override
    public TokenResponse login(String username, String password) {
        Instant now = Instant.now();
        var login = credentials.useAttempt(username.toLowerCase(Locale.ROOT), MAX_LOGIN_ATTEMPTS, now,
                now.plus(LOGIN_LOCK));
        boolean matches = fits(password) && passwords.matches(password,
                login.map(CredentialRepository.Login::passwordHash).orElse(noLoginHash));
        if (login.isEmpty() || !matches) {
            log.info("sign-in refused: wrong username or password");
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "LOGIN_FAILED",
                    "Wrong username or password. After 5 wrong tries the login is locked for 15 minutes");
        }
        credentials.clearAttempts(login.get().accountId());
        return startSession(accounts.findById(login.get().accountId()).orElseThrow(), now);
    }

    @Override
    @Transactional
    public void createLogin(Long accountId, String username, String password) {
        String name = requireFreeUsername(username);
        if (!fits(password)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Password is too long",
                    Map.of("password", "Use at most 72 bytes"));
        }
        if (!credentials.create(accountId, name, passwords.encode(password))) {
            throw new ConflictException("LOGIN_EXISTS", "This mobile already has a login. Sign in instead");
        }
    }

    /** Refusals throw, but ending a copied session must still be saved. */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenResponse refresh(String refreshToken) {
        byte[] current = sha256(refreshToken);
        String next = newRefreshToken();
        Instant now = Instant.now();
        var accountId = sessions.rotate(current, sha256(next), now);
        if (accountId.isEmpty()) {
            if (sessions.revokeReplayed(current, now)) {
                log.warn("used refresh token presented again, session revoked");
            }
            throw signInAgain();
        }
        Account account = accounts.findById(accountId.get()).orElseThrow();
        if (!account.isActive()) {
            sessions.revoke(sha256(next), now);
            throw signInAgain();
        }
        return tokens(account, next);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        sessions.revoke(sha256(refreshToken), Instant.now());
        log.info("signed out");
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse account(Long accountId) {
        return accounts.findById(accountId).map(this::describe)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

    /** No SMS provider is connected yet, so only the local and test profiles have a code to use. */
    private String codeToSend() {
        String fixed = auth.otp().fixedCode();
        if (!StringUtils.hasText(fixed)) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "OTP_DELIVERY_UNAVAILABLE",
                    "Sign-in codes cannot be sent yet");
        }
        return fixed;
    }

    /** Requests for one username wait for each other, so two cannot both find it free. */
    private String requireFreeUsername(String username) {
        String name = username.toLowerCase(Locale.ROOT);
        locks.acquire("username:" + name);
        if (credentials.isTaken(name)) {
            throw new ConflictException("USERNAME_TAKEN", "That username is taken. Choose another");
        }
        return name;
    }

    private UUID checkCode(String phone, String code, Instant now) {
        var challenge = challenges.useAttempt(phone, auth.otp().maxAttempts(), now)
                .orElseThrow(AuthServiceImpl::wrongCode);
        if (!MessageDigest.isEqual(challenge.codeHash(), hash(phone, code))) {
            log.info("sign-in refused: wrong code");
            throw wrongCode();
        }
        return challenge.id();
    }

    private void consume(UUID challenge, Instant now) {
        if (!challenges.consume(challenge, now)) {
            throw wrongCode();
        }
    }

    private TokenResponse startSession(Account account, Instant now) {
        if (!account.isActive()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "This account is disabled");
        }
        String refreshToken = newRefreshToken();
        sessions.insert(account.getId(), sha256(refreshToken), now, now.plus(auth.refreshTokenTtl()));
        log.info("signed in account={}", account.getId());
        return tokens(account, refreshToken);
    }

    /** BCrypt reads at most 72 bytes. */
    private static boolean fits(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private TokenResponse tokens(Account account, String refreshToken) {
        return new TokenResponse(accessTokens.issue(account.getId()), "Bearer",
                accessTokens.lifetime().toSeconds(), refreshToken, describe(account));
    }

    private AccountResponse describe(Account account) {
        var held = roles.findByAccountIdAndRevokedAtIsNull(account.getId()).stream()
                .map(assignment -> new AccountResponse.Role(assignment.getTempleId(), assignment.getRole()))
                .toList();
        return new AccountResponse(account.getId(), account.getPhone(), account.getFullName(), held);
    }

    /** Keyed, so a copy of the database alone cannot be used to work out a 6-digit code. */
    private byte[] hash(String phone, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(("otp:" + phone + ":" + code).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    private static byte[] sha256(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static BusinessException wrongCode() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "OTP_INVALID",
                "The code is wrong or no longer valid. Request a new one");
    }

    private static BusinessException signInAgain() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Sign in again");
    }
}
