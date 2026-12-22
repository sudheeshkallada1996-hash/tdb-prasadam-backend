package com.tdb.gateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The web pages, API, API docs and health probes are routed. Anything else returns 404 at the gateway. */
@Configuration(proxyBeanMethods = false)
class RouteConfig {
    private static final Logger log = LoggerFactory.getLogger(RouteConfig.class);

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder, @Value("${gateway.backend-uri}") String backendUri) {
        log.info("gateway routes ready backend={}", backendUri);
        return builder.routes()
                .route("prasadam-api", route -> route.path("/api/v1/**").uri(backendUri))
                .route("prasadam-pages", route -> route.path("/", "/index.html", "/app.js", "/app.css").uri(backendUri))
                .route("prasadam-docs", route -> route.path("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").uri(backendUri))
                .route("prasadam-health", route -> route.path("/actuator/health/**").uri(backendUri))
                .build();
    }
}
