package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.request.GrantRoleRequest;
import com.tdb.prasadam.dto.response.StaffResponse;
import com.tdb.prasadam.entity.Account;
import com.tdb.prasadam.entity.RoleAssignment;
import com.tdb.prasadam.entity.StaffRole;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.repository.AccountRepository;
import com.tdb.prasadam.repository.IdempotencyLocks;
import com.tdb.prasadam.repository.RoleAssignmentRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.AuthService;
import com.tdb.prasadam.service.GrantedRole;
import com.tdb.prasadam.service.StaffService;
import com.tdb.prasadam.util.PhoneNumbers;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffServiceImpl implements StaffService {
    private static final Logger log = LoggerFactory.getLogger(StaffServiceImpl.class);

    private final RoleAssignmentRepository roles;
    private final AccountRepository accounts;
    private final TempleRepository temples;
    private final IdempotencyLocks locks;
    private final AuthService auth;

    public StaffServiceImpl(RoleAssignmentRepository roles, AccountRepository accounts,
                            TempleRepository temples, IdempotencyLocks locks, AuthService auth) {
        this.roles = roles;
        this.accounts = accounts;
        this.temples = temples;
        this.locks = locks;
        this.auth = auth;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaffResponse> list(Long templeId) {
        requireTemple(templeId);
        return roles.findActiveStaff(templeId);
    }

    @Override
    @Transactional
    public GrantedRole grant(Long templeId, GrantRoleRequest request, Long grantedBy) {
        requireTemple(templeId);
        lockStaff(templeId);
        String phone = PhoneNumbers.normalise(request.phone());
        boolean login = request.username() != null || request.password() != null;
        if (login && (request.username() == null || request.password() == null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Give both a username and a password, or neither");
        }
        // The person need not have signed in yet. Their first sign-in finds this account.
        boolean isNew = accounts.insertIfMissing(phone, String.valueOf(grantedBy)) == 1;
        Account account = accounts.findByPhone(phone).orElseThrow();
        // Setting a password on an existing account would let one temple's admin sign in as that person.
        if (login && !isNew) {
            throw new ConflictException("PHONE_ALREADY_KNOWN", "This mobile is already registered. Give the role "
                    + "without a username. The person sets a password with Create account");
        }
        if (login) {
            auth.createLogin(account.getId(), request.username(), request.password());
        }
        var held = roles.findByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(account.getId(), templeId,
                request.role());
        if (held.isPresent()) {
            return new GrantedRole(describe(held.get(), account), false);
        }
        RoleAssignment saved = roles.saveAndFlush(new RoleAssignment(account.getId(), templeId, request.role()));
        log.info("role granted temple={} role={} account={}", templeId, request.role(), account.getId());
        return new GrantedRole(describe(saved, account), true);
    }

    @Override
    @Transactional
    public void revoke(Long templeId, Long assignmentId) {
        // Two admins removing each other at once would otherwise both pass the last-admin check.
        lockStaff(templeId);
        RoleAssignment assignment = roles.findByIdAndTempleIdAndRevokedAtIsNull(assignmentId, templeId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found"));
        if (assignment.getRole() == StaffRole.ADMIN
                && roles.countByTempleIdAndRoleAndRevokedAtIsNull(templeId, StaffRole.ADMIN) == 1) {
            throw new ConflictException("LAST_ADMIN", "A temple must keep at least one admin");
        }
        assignment.revoke(Instant.now());
        log.info("role removed temple={} role={} account={}", templeId, assignment.getRole(),
                assignment.getAccountId());
    }

    private void requireTemple(Long templeId) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
    }

    private void lockStaff(Long templeId) {
        locks.acquire("staff:" + templeId);
    }

    private static StaffResponse describe(RoleAssignment assignment, Account account) {
        return new StaffResponse(assignment.getId(), account.getPhone(), account.getFullName(), assignment.getRole());
    }
}
