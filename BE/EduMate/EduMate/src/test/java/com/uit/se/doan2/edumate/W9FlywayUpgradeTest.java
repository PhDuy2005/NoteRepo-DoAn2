package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Explicitly isolated upgrade test; schema must be newly created and empty. */
class W9FlywayUpgradeTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "W9_UPGRADE_DB_URL",
            matches = "jdbc:mysql://127\\.0\\.0\\.1:13329/w9_flyway_upgrade")
    void upgradesV14WithLegacyQueueAndValidatesHistory() throws Exception {
        String url = System.getenv("W9_UPGRADE_DB_URL");
        if (!"jdbc:mysql://127.0.0.1:13329/w9_flyway_upgrade".equals(url)) {
            throw new IllegalStateException("Refusing non-isolated upgrade datasource");
        }
        String user = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        try (var connection = DriverManager.getConnection(url, user, password)) {
            assertThat(connection.getCatalog()).isEqualTo("w9_flyway_upgrade");
            try (var tables = connection.getMetaData().getTables(connection.getCatalog(), null, "%", null)) {
                assertThat(tables.next()).as("upgrade schema must start empty").isFalse();
            }
        }
        Flyway.configure().dataSource(url, user, password).target("14").load().migrate();
        try (var connection = DriverManager.getConnection(url, user, password);
                var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO app_user(id,username,password_hash,enabled,token_version,"
                    + "created_at,updated_at) "
                    + "VALUES(801,'w9_flyway_fixture','fictional',1,0,NOW(6),NOW(6))");
            sql.executeUpdate("INSERT INTO student_profile(user_id,full_name,zone_id,target_session_minutes,"
                    + "max_daily_minutes,preferred_period,input_version,created_at,updated_at) "
                    + "VALUES(801,'Simulated Student','UTC',60,240,'ANY',0,NOW(6),NOW(6))");
            sql.executeUpdate("INSERT INTO planning_run(id,owner_id,week_start,idempotency_key,status,claim_token,"
                    + "lease_until,deadline_at,created_at,updated_at) VALUES "
                    + "(801,801,'2026-12-21','first','RUNNING','first-token',NOW(6)+INTERVAL 1 MINUTE,"
                    + "NOW(6)+INTERVAL 1 HOUR,NOW(6)-INTERVAL 5 MINUTE,NOW(6)),"
                    + "(802,801,'2026-12-21','second','RUNNING','second-token',NOW(6)+INTERVAL 1 MINUTE,"
                    + "NOW(6)+INTERVAL 1 HOUR,NOW(6)-INTERVAL 4 MINUTE,NOW(6))");
        }
        var flyway = Flyway.configure().dataSource(url, user, password).load();
        flyway.migrate();
        flyway.validate();
        try (var connection = DriverManager.getConnection(url, user, password); var sql = connection.createStatement();
                var rows = sql.executeQuery("SELECT id,status,mode,error_code,claim_token "
                        + "FROM planning_run ORDER BY id")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("status")).isEqualTo("RUNNING");
            assertThat(rows.getString("mode")).isEqualTo("GENERATE");
            assertThat(rows.getString("claim_token")).isEqualTo("first-token");
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("status")).isEqualTo("STALE");
            assertThat(rows.getString("error_code")).isEqualTo("RUN_SUPERSEDED");
            assertThat(rows.getString("claim_token")).isNull();
            assertThat(rows.next()).isFalse();
        }
    }
}
