package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.response.TempleResponse;
import com.tdb.prasadam.entity.RoleAssignment;
import com.tdb.prasadam.entity.StaffRole;
import com.tdb.prasadam.repository.CounterRepository;
import com.tdb.prasadam.repository.RoleAssignmentRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.security.Permission;
import com.tdb.prasadam.service.TempleService;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TempleServiceImpl implements TempleService {
    private final TempleRepository temples;
    private final CounterRepository counters;
    private final RoleAssignmentRepository roles;

    public TempleServiceImpl(TempleRepository temples, CounterRepository counters, RoleAssignmentRepository roles) {
        this.temples = temples;
        this.counters = counters;
        this.roles = roles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TempleResponse> list(Long accountId) {
        var held = roles.findByAccountIdAndRevokedAtIsNull(accountId);
        return temples.findByActiveTrueOrderByName().stream()
                .map(temple -> {
                    List<StaffRole> mine = held.stream()
                            .filter(assignment -> assignment.getTempleId().equals(temple.getId()))
                            .map(RoleAssignment::getRole)
                            .toList();
                    return new TempleResponse(temple.getId(), temple.getCode(), temple.getName(),
                            counters.findByTempleIdAndActiveTrueOrderByName(temple.getId()).stream()
                                    .map(counter -> new TempleResponse.Counter(counter.getCode(), counter.getName()))
                                    .toList(),
                            mine,
                            Arrays.stream(Permission.values())
                                    .filter(permission -> mine.stream().anyMatch(permission::allows))
                                    .toList());
                })
                .toList();
    }
}
