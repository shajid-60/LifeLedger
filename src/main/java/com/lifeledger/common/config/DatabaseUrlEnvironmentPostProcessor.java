package com.lifeledger.common.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Lets the app take its database from one {@code DATABASE_URL} in the form most hosts hand out,
 * {@code postgresql://user:password@host:port/database}, as Render's Blueprint ({@code render.yaml})
 * does with {@code fromDatabase: connectionString}. It is turned into the JDBC URL, user name and password
 * Spring expects.
 * <p>
 * The explicit variables still win: if {@code DB_URL} is set, {@code DATABASE_URL} is ignored, and
 * {@code DB_USERNAME} / {@code DB_PASSWORD} override the user and password inside it. With neither set,
 * nothing changes and the defaults in {@code application.yml} apply.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "databaseUrl";
    private static final int DEFAULT_PORT = 5432;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (!StringUtils.hasText(databaseUrl) || StringUtils.hasText(environment.getProperty("DB_URL"))) {
            return;
        }
        Map<String, Object> properties = toDatasourceProperties(databaseUrl.trim());
        if (StringUtils.hasText(environment.getProperty("DB_USERNAME"))) {
            properties.remove("spring.datasource.username");
        }
        if (StringUtils.hasText(environment.getProperty("DB_PASSWORD"))) {
            properties.remove("spring.datasource.password");
        }
        environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, properties));
    }

    /**
     * @throws IllegalStateException if the value is not a {@code postgres://} or {@code postgresql://} URL
     *                               with a host and a database name (the message never contains the password)
     */
    static Map<String, Object> toDatasourceProperties(String databaseUrl) {
        URI uri;
        try {
            uri = new URI(databaseUrl);
        } catch (URISyntaxException e) {
            throw invalid("it is not a valid URL");
        }
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw invalid("it must start with postgresql://");
        }
        String database = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
        if (!StringUtils.hasText(uri.getHost()) || database.isEmpty()) {
            throw invalid("it needs a host and a database name");
        }

        int port = uri.getPort() == -1 ? DEFAULT_PORT : uri.getPort();
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + ":" + port + "/" + database
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());

        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", jdbcUrl);
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            properties.put("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            if (colon >= 0) {
                properties.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
            }
        }
        return properties;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    private static IllegalStateException invalid(String reason) {
        return new IllegalStateException("DATABASE_URL cannot be used: " + reason);
    }
}
