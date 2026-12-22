package com.tdb.prasadam.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class TimeConfig {
    @Bean
    Clock businessClock(@Value("${prasadam.business-zone}") ZoneId businessZone) {
        return Clock.system(businessZone);
    }
}
