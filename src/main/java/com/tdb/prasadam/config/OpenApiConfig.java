package com.tdb.prasadam.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(info = @Info(
        title = "TDB Prasadam API",
        version = "v1",
        description = "Backend foundation. Each response includes an X-Request-ID for troubleshooting."))
public class OpenApiConfig {
}
