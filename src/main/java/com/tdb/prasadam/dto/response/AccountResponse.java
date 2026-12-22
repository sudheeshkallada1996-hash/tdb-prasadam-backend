package com.tdb.prasadam.dto.response;

import com.tdb.prasadam.entity.StaffRole;
import java.util.List;

/** An empty list of roles means an ordinary devotee. */
public record AccountResponse(Long id, String phone, String fullName, List<Role> roles) {

    public record Role(Long templeId, StaffRole role) {}
}
