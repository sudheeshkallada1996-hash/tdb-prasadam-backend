package com.tdb.prasadam.controller;

import java.time.LocalDate;

import com.tdb.prasadam.dto.response.ServiceInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StatusControllerTest {

    @Test
    void wrapsServiceResultWithTheIncomingRequestId() {
        var info = new ServiceInfo("test-service", "Asia/Kolkata", LocalDate.of(2026, 12, 22));
        var controller = new StatusController(() -> info);

        var response = controller.status("request-42");

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isEqualTo(info);
        assertThat(response.requestId()).isEqualTo("request-42");
        assertThat(response.timestamp()).isNotNull();
    }
}
