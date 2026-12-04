package com.lifeledger.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The app has no web page of its own, so opening the bare domain sends the visitor to Swagger UI
 * instead of a 401. {@code GET /} is public in {@code SecurityConfig}.
 */
@Configuration
public class RootRedirectConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/", "/swagger-ui/index.html");
    }
}
