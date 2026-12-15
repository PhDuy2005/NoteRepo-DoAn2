package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;


class TaskMigrationIntegrationTest {
    @Test
    void upgradeV5PreservesRowsAndEnforcesOwnerCourseForeignKey() throws Exception {
        String url = System.getenv("W4_UPGRADE_DB_URL");
        org.junit.jupiter.api.Assumptions.assumeTrue(
                url != null, "Dedicated empty upgrade catalog not supplied");
        String user = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        if (!IsolatedTestDatasource.isAllowed(url) || !url.contains("/app_test")) {
            throw new IllegalStateException("Upgrade requires isolated app_test catalog");
        }
        try (var connection = DriverManager.getConnection(url, user, password)) {
            IsolatedTestDatasource.verify(
                    url, url, connection.getMetaData().getURL(), connection.getCatalog());
            try (var statement = connection.createStatement()) {
                try (var rows =
                        statement.executeQuery(
                                "SELECT COUNT(*) FROM information_schema.tables "
                                        + "WHERE table_schema = 'app_test'")) {
                    rows.next();
                    if (rows.getInt(1) != 0) {
                        throw new IllegalStateException("Upgrade catalog must be empty");
                    }
                }
            }
        }
        Flyway.configure().dataSource(url, user, password).target("5").load().migrate();
        try (var connection = DriverManager.getConnection(url, user, password);
                var stmt = connection.createStatement()) {
            stmt.executeUpdate(
                    "INSERT INTO app_user(id,username,password_hash,created_at,updated_at) VALUES "
                        + "(90001,'w4_user_a','x',NOW(),NOW()),(90002,'w4_user_b','x',NOW(),NOW())");
            stmt.executeUpdate(
                    "INSERT INTO"
                        + " student_profile(user_id,full_name,zone_id,target_session_minutes,"
                        + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
                        + " VALUES "
                        + "(90001,'A','UTC',60,180,'ANY',0,NOW(),NOW()),(90002,'B','UTC',60,180,'ANY',0,NOW(),NOW())");
            stmt.executeUpdate(
                    "INSERT INTO course(id,owner_id,name,color) VALUES"
                        + " (90001,90001,'Legacy','#4765BC')");
            stmt.executeUpdate("INSERT INTO busy_block(id,owner_id,title,kind,weekday,start_minute,end_minute,"
                    + "created_at,updated_at) VALUES "
                    + "(90001,90001,'Legacy availability','WEEKLY',1,480,540,NOW(),NOW())");
        }
        Flyway.configure().dataSource(url, user, password).load().migrate();
        try (var connection = DriverManager.getConnection(url, user, password);
                var stmt = connection.createStatement()) {
            try (var rows =
                    stmt.executeQuery(
                            "SELECT name FROM course WHERE id=90001 AND owner_id=90001")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("Legacy");
            }
            try (var rows = stmt.executeQuery("SELECT title FROM busy_block WHERE id=90001 AND owner_id=90001")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("Legacy availability");
            }
            String crossOwner =
                    "INSERT INTO academic_task(owner_id,course_id,title,type,deadline_at,"
                            + "estimated_minutes,remaining_minutes,importance_tenths) VALUES "
                            + "(90002,90001,'Wrong owner','OTHER','2099-01-01',60,60,10)";
            assertThatThrownBy(() -> stmt.executeUpdate(crossOwner))
                    .isInstanceOf(SQLException.class);
        }
    }
}
