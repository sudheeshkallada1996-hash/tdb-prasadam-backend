package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.StaffResponse;

/** Created is false when the person already held the role. */
public record GrantedRole(StaffResponse staff, boolean created) {}
