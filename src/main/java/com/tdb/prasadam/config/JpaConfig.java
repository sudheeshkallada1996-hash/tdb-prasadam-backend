package com.tdb.prasadam.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.security.Principal;
import java.time.Instant;
import java.util.Optional;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "currentAuditor", dateTimeProviderRef = "auditTime")
public class JpaConfig {

    @Bean
    AuditorAware<String> currentAuditor() {
        return () -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                Principal principal = attributes.getRequest().getUserPrincipal();
                if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
                    return Optional.of(principal.getName());
                }
            }
            return Optional.of("system");
        };
    }

    @Bean
    DateTimeProvider auditTime() {
        return () -> Optional.of(Instant.now());
    }
}
