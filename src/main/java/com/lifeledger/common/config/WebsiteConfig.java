package com.lifeledger.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The website in {@code src/main/resources/static} is a single page: {@code /} serves {@code index.html}
 * (Spring Boot's welcome page) and its screens use {@code #/...} routes. The one real path is
 * {@code /passport/{code}}, which product QR codes point to; it serves the same page, which then shows that
 * passport. The REST API stays under {@code /api/v1}.
 */
@Configuration
public class WebsiteConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/passport/{code}").setViewName("forward:/index.html");
    }
}
