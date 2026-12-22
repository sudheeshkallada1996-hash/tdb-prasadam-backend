package com.tdb.prasadam.dto.response;

import com.tdb.prasadam.entity.StaffRole;

/** One role held by one person at a temple. The id is used to remove it. */
public record StaffResponse(Long id, String phone, String fullName, StaffRole role) {}
