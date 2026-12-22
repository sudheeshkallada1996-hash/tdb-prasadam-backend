package com.tdb.prasadam.security;

import com.tdb.prasadam.repository.RoleAssignmentRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Checks the caller's role at one temple. Used as {@code @access} in {@code @PreAuthorize}. */
@Component("access")
public class TempleAccess {
    private final RoleAssignmentRepository roles;

    TempleAccess(RoleAssignmentRepository roles) {
        this.roles = roles;
    }

    public boolean has(Long templeId, Permission permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUser user)) {
            return false;
        }
        return roles.findByAccountIdAndTempleIdAndRevokedAtIsNull(user.accountId(), templeId).stream()
                .anyMatch(assignment -> permission.allows(assignment.getRole()));
    }
}
