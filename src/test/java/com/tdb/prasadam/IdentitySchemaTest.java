package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tdb.prasadam.catalogue.Temple;
import com.tdb.prasadam.catalogue.TempleRepository;
import com.tdb.prasadam.identity.Account;
import com.tdb.prasadam.identity.AccountRepository;
import com.tdb.prasadam.identity.OtpChallenge;
import com.tdb.prasadam.identity.RefreshSession;
import com.tdb.prasadam.identity.RoleAssignment;
import com.tdb.prasadam.identity.RoleAssignmentRepository;
import com.tdb.prasadam.identity.StaffRole;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
@Import(PrasadamApplicationTest.Database.class)
class IdentitySchemaTest {
    private static final Instant NOW = Instant.parse("2026-12-22T06:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(300);

    @Autowired
    AccountRepository accounts;
    @Autowired
    TempleRepository temples;
    @Autowired
    RoleAssignmentRepository roles;
    @Autowired
    EntityManager em;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void newAccountHasNoStaffRolesAndNoProfileName() {
        Account saved = accounts.save(new Account(phone()));

        Account found = accounts.findByPhone(saved.getPhone()).orElseThrow();
        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.isActive()).isTrue();
        assertThat(found.getFullName()).isNull();
        assertThat(found.getCreatedBy()).isEqualTo("system");
        assertThat(roles.findByAccountIdAndRevokedAtIsNull(found.getId()).size()).isEqualTo(0);
    }

    @Test
    void phoneIsUniqueAndMustBeNormalised() {
        String phone = phone();
        accounts.save(new Account(phone));

        rejected(() -> accounts.save(new Account(phone)));
        rejected(() -> accounts.save(new Account("9876543210")));
        rejected(() -> accounts.save(new Account("+91 9876543210")));
    }

    @Test
    void rolesAreScopedToOneTempleAndCanBeGrantedAgainAfterRevocation() {
        Long account = accounts.save(new Account(phone())).getId();
        Long first = temple();
        Long second = temple();
        RoleAssignment assignment = roles.save(new RoleAssignment(account, first, StaffRole.MANAGER));

        assertThat(isManager(account, first)).isTrue();
        assertThat(isManager(account, second)).isFalse();
        rejected(() -> roles.save(new RoleAssignment(account, first, StaffRole.MANAGER)));

        assignment.revoke(NOW);
        roles.save(assignment);
        assertThat(isManager(account, first)).isFalse();

        roles.save(new RoleAssignment(account, first, StaffRole.MANAGER));
        assertThat(isManager(account, first)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from role_assignments where account_id = ?",
                Long.class, account)).isEqualTo(2L);
    }

    @Test
    void unknownRolesAndTemplesAreRejected() {
        Long account = accounts.save(new Account(phone())).getId();
        Long temple = temple();

        rejected(() -> roles.save(new RoleAssignment(account, -1L, StaffRole.FINANCE)));
        rejected(() -> jdbc.update("""
                insert into role_assignments
                    (account_id, temple_id, role, created_at, updated_at, created_by, updated_by)
                values (?, ?, 'ADMIN', now(), now(), 'test', 'test')""", account, temple));
    }

    @Test
    void onlyOneCodePerPhoneIsOpenUntilItIsSuperseded() {
        String phone = phone();
        UUID first = challenge(phone);
        rejected(() -> challenge(phone));

        jdbc.update("update otp_challenges set superseded_at = now() where id = ?", first);
        UUID second = challenge(phone);

        assertThat(second.equals(first)).isFalse();
        rejected(() -> jdbc.update("update otp_challenges set consumed_at = now() where id = ?", first));
    }

    @Test
    void refreshTokensAreUniqueAndStoredAsHashes() {
        Long account = accounts.save(new Account(phone())).getId();
        byte[] hash = hash();
        session(account, hash);

        rejected(() -> session(account, hash));
        rejected(() -> session(account, "plain-token".getBytes()));
        rejected(() -> session(-1L, hash()));
    }

    private boolean isManager(Long account, Long temple) {
        return roles.existsByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(account, temple, StaffRole.MANAGER);
    }

    private Long temple() {
        String code = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return temples.save(new Temple(code, "Test temple")).getId();
    }

    private UUID challenge(String phone) {
        var challenge = new OtpChallenge(phone, hash(), NOW, LATER);
        persist(challenge);
        return challenge.getId();
    }

    private void session(Long account, byte[] hash) {
        persist(new RefreshSession(account, hash, NOW, LATER));
    }

    private void persist(Object entity) {
        tx.executeWithoutResult(status -> em.persist(entity));
    }

    private static void rejected(Runnable change) {
        assertThatThrownBy(change::run).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static String phone() {
        return "+91" + ThreadLocalRandom.current().nextLong(6_000_000_000L, 10_000_000_000L);
    }

    private static byte[] hash() {
        byte[] bytes = new byte[32];
        ThreadLocalRandom.current().nextBytes(bytes);
        return bytes;
    }
}
