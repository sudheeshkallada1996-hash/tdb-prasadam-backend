package com.tdb.prasadam.dto.response;

import com.tdb.prasadam.entity.StaffRole;
import com.tdb.prasadam.security.Permission;
import java.util.List;

/** A temple with what the caller may do there. An empty list of roles means an ordinary devotee. */
public record TempleResponse(Long id, String code, String name, List<Counter> counters,
                             List<StaffRole> roles, List<Permission> permissions) {

    public record Counter(String code, String name) {}
}
