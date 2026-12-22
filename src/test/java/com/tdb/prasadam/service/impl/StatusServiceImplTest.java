package com.tdb.prasadam.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.tdb.prasadam.dto.response.ServiceInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class StatusServiceImplTest {

    @ParameterizedTest
    @CsvSource({
            "2026-12-21T18:29:59Z, 2026-12-21",
            "2026-12-21T18:30:00Z, 2026-12-22"
    })
    void businessDateChangesAtIndianMidnight(Instant instant, LocalDate expectedDate) {
        var clock = Clock.fixed(instant, ZoneId.of("Asia/Kolkata"));
        var service = new StatusServiceImpl("test-service", clock);

        assertThat(service.getStatus())
                .isEqualTo(new ServiceInfo("test-service", "Asia/Kolkata", expectedDate));
    }
}
