package com.tdb.prasadam.service.impl;

import java.time.Clock;
import java.time.LocalDate;

import com.tdb.prasadam.dto.response.ServiceInfo;
import com.tdb.prasadam.service.StatusService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class StatusServiceImpl implements StatusService {
    private final String serviceName;
    private final Clock businessClock;

    public StatusServiceImpl(@Value("${spring.application.name}") String serviceName, Clock businessClock) {
        this.serviceName = serviceName;
        this.businessClock = businessClock;
    }

    @Override
    public ServiceInfo getStatus() {
        return new ServiceInfo(serviceName, businessClock.getZone().getId(), LocalDate.now(businessClock));
    }
}
