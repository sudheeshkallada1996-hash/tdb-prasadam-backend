package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.GrantRoleRequest;
import com.tdb.prasadam.dto.response.StaffResponse;
import java.util.List;

public interface StaffService {
    List<StaffResponse> list(Long templeId);

    /** Granting a role the person already holds changes nothing. */
    GrantedRole grant(Long templeId, GrantRoleRequest request, Long grantedBy);

    void revoke(Long templeId, Long assignmentId);
}
