package com.lifeledger.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI (/swagger-ui.html) gets an "Authorize" button: log in with POST /api/v1/auth/login
 * and paste the accessToken there to call protected endpoints.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "LifeLedger API", version = "v1",
                description = "Digital product passports: products, service history, ownership"),
        security = @SecurityRequirement(name = OpenApiConfig.BEARER))
@SecurityScheme(name = OpenApiConfig.BEARER, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";
}
