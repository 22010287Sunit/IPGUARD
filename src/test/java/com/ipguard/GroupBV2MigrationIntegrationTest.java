package com.ipguard;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest
class GroupBV2MigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_group_b_test")
            .withUsername("ipguard_test_app")
            .withPassword("ipguard_test_password");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void appliesBothGroupsAndSeedsOnlyRequestedReferenceRows() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN (" +
                "'product','portfolio_product','portfolio_patent','jurisdiction','data_provider','source_reference'," +
                "'standard_status_code','patent_record','product_patent','patent_family','patent_family_member'," +
                "'patent_relationship','patent_status_observation','patent_term_observation')", Integer.class)).isEqualTo(14);
        assertThat(jdbc.queryForObject("SELECT active FROM jurisdiction WHERE code='US'", Boolean.class)).isTrue();
        assertThat(jdbc.queryForList("SELECT code FROM standard_status_code ORDER BY code", String.class))
                .containsExactly("ABANDONED", "EXPIRED", "GRANTED", "PENDING", "UNKNOWN", "WITHDRAWN");
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success=TRUE ORDER BY installed_rank", Integer.class))
                .containsExactly(1, 2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM role", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM permission", Integer.class)).isEqualTo(6);
    }

    @Test
    void rejectsSelfReferentialPatentRelationship() {
        long user = insertUser();
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        long patent = insertPatent(jurisdiction, user, "US-TEST-1");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO patent_relationship " +
                "(from_patent_id,to_patent_id,relationship_type,review_state,created_by_user_id) VALUES (?,?,'PRIORITY','UNVERIFIED',?)",
                patent, patent, user)).isInstanceOf(RuntimeException.class);
    }

    private long insertUser() {
        jdbc.update("INSERT INTO app_user (email,password_hash,display_name,account_status) VALUES ('groupb@example.invalid','test','Test','ACTIVE')");
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email='groupb@example.invalid'", Long.class);
    }

    private long insertPatent(long jurisdiction, long user, String id) {
        jdbc.update("INSERT INTO patent_record (jurisdiction_id,record_kind,normalized_identifier,identifier_display,created_by_user_id) VALUES (?,'APPLICATION',?,?,?)", jurisdiction,id,id,user);
        return jdbc.queryForObject("SELECT patent_id FROM patent_record WHERE normalized_identifier=?", Long.class,id);
    }
}
