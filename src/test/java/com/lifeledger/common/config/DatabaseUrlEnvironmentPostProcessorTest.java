package com.lifeledger.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Turning a host's {@code DATABASE_URL} (Render Blueprint, Railway, Heroku style) into Spring's datasource
 * settings, and leaving explicit {@code DB_*} variables in charge.
 */
class DatabaseUrlEnvironmentPostProcessorTest {

    private final DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

    private MockEnvironment process(MockEnvironment environment) {
        processor.postProcessEnvironment(environment, new SpringApplication());
        return environment;
    }

    @Test
    void renderConnectionString_becomesJdbcUrlUserAndPassword() {
        MockEnvironment env = process(new MockEnvironment().withProperty("DATABASE_URL",
                "postgresql://lifeledger:s3cret@dpg-abc123-a:5432/lifeledger"));

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://dpg-abc123-a:5432/lifeledger");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("lifeledger");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("s3cret");
    }

    @Test
    void postgresScheme_defaultPort_andQueryParametersAreKept() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties(
                "postgres://app:pw@db.example.com/ledger?sslmode=require");

        assertThat(props).containsEntry("spring.datasource.url",
                "jdbc:postgresql://db.example.com:5432/ledger?sslmode=require");
    }

    @Test
    void percentEncodedPassword_isDecoded_plusStaysAPlus() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties(
                "postgresql://app:p%40ss%3Aw+rd@db:5432/ledger");

        assertThat(props).containsEntry("spring.datasource.password", "p@ss:w+rd");
    }

    @Test
    void urlWithoutCredentials_setsOnlyTheJdbcUrl() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties("postgresql://db:6543/ledger");

        assertThat(props).containsOnlyKeys("spring.datasource.url");
        assertThat(props.get("spring.datasource.url")).isEqualTo("jdbc:postgresql://db:6543/ledger");
    }

    @Test
    void explicitDbUrl_wins_andDatabaseUrlIsIgnored() {
        MockEnvironment env = process(new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://other:5432/x")
                .withProperty("DATABASE_URL", "postgresql://u:p@db:5432/ledger"));

        assertThat(env.getPropertySources().contains(DatabaseUrlEnvironmentPostProcessor.SOURCE_NAME)).isFalse();
    }

    @Test
    void explicitUsernameAndPassword_overrideTheOnesInTheUrl() {
        MockEnvironment env = process(new MockEnvironment()
                .withProperty("DATABASE_URL", "postgresql://u:p@db:5432/ledger")
                .withProperty("DB_USERNAME", "admin")
                .withProperty("DB_PASSWORD", "other"));

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://db:5432/ledger");
        assertThat(env.getPropertySources().get(DatabaseUrlEnvironmentPostProcessor.SOURCE_NAME).containsProperty(
                "spring.datasource.username")).isFalse();
        assertThat(env.getPropertySources().get(DatabaseUrlEnvironmentPostProcessor.SOURCE_NAME).containsProperty(
                "spring.datasource.password")).isFalse();
    }

    @Test
    void noDatabaseUrl_changesNothing() {
        StandardEnvironment env = new StandardEnvironment();
        int before = env.getPropertySources().size();

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getPropertySources().size()).isEqualTo(before);
    }

    @Test
    void wrongSchemeOrMissingParts_failClearly_withoutLeakingThePassword() {
        assertThatThrownBy(() -> DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties("mysql://u:topsecret@db/x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("postgresql://")
                .hasMessageNotContaining("topsecret");
        assertThatThrownBy(() -> DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties("postgresql://u:p@db:5432/"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("database name");
    }
}
