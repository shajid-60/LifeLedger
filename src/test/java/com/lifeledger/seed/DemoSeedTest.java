package com.lifeledger.seed;

import com.lifeledger.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the dev-only demo seed twice against the migrated schema: it must load cleanly and be
 * idempotent, because Flyway re-runs a repeatable migration every time the file changes.
 */
class DemoSeedTest extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void demoSeed_loadsAndIsIdempotent() {
        ResourceDatabasePopulator seed = new ResourceDatabasePopulator(
                new ClassPathResource("db/seed/R__m3_demo_seed.sql"));

        seed.execute(dataSource);
        seed.execute(dataSource);

        assertThat(count("SELECT count(*) FROM users WHERE email LIKE '%@lifeledger.dev'")).isEqualTo(5);
        assertThat(count("SELECT count(*) FROM products WHERE public_code LIKE 'LLDEMO%'")).isEqualTo(2);
        assertThat(count("""
                SELECT count(*) FROM service_records r JOIN products p ON p.id = r.product_id
                WHERE p.public_code = 'LLDEMO0001'""")).isEqualTo(3);
        assertThat(count("""
                SELECT count(*) FROM service_records r JOIN products p ON p.id = r.product_id
                WHERE p.public_code = 'LLDEMO0001' AND r.voided""")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM ownership_transfers t JOIN products p ON p.id = t.product_id
                WHERE p.public_code = 'LLDEMO0002' AND t.status = 'PENDING'""")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM ownership_history h JOIN products p ON p.id = h.product_id
                WHERE p.public_code LIKE 'LLDEMO%' AND h.owned_to IS NULL""")).isEqualTo(2);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
