package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class ManualSessionMigrationIntegrationTest {
    @Test
    void upgradesV2ThroughV10KeepingUsersAuditsAndAllocations() throws SQLException {
        String url = System.getenv("W7_UPGRADE_DB_URL");
        Assumptions.assumeTrue(url != null, "Dedicated empty upgrade catalog not supplied");
        String user = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        if (!IsolatedTestDatasource.isAllowed(url) || !url.contains("/app_test")) {
            throw new IllegalStateException("Upgrade requires isolated app_test catalog");
        }
        try (var connection = DriverManager.getConnection(url, user, password);
                var statement = connection.createStatement()) {
            IsolatedTestDatasource.verify(url, url, connection.getMetaData().getURL(), connection.getCatalog());
            try (var rows = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
                rows.next();
                assertThat(rows.getInt(1)).isZero();
            }
            Flyway.configure().dataSource(url, user, password).target("2").load().migrate();
            statement.executeUpdate("""
                    INSERT INTO app_user(id,username,password_hash,created_at,updated_at) VALUES
                    (97001,'w7_legacy','x',NOW(),NOW()),(97002,'w7_foreign','x',NOW(),NOW())
                    """);
            Flyway.configure().dataSource(url, user, password).target("10").load().migrate();
            statement.executeUpdate("""
                    INSERT INTO student_profile(user_id,full_name,zone_id,target_session_minutes,
                    max_daily_minutes,preferred_period,input_version,created_at,updated_at) VALUES
                    (97001,'Legacy','UTC',60,180,'ANY',0,NOW(),NOW())
                    """);
            statement.executeUpdate("""
                    INSERT INTO busy_block(id,owner_id,title,kind,weekday,start_minute,end_minute,created_at,updated_at)
                    VALUES (97001,97001,'Legacy','WEEKLY',1,540,570,NOW(),NOW())
                    """);
            statement.executeUpdate("""
                    INSERT INTO manual_override_audit(id,owner_id,actor_id,busy_block_id,action,details_json,created_at)
                    VALUES (97001,97001,97001,97001,'BUSY_BLOCK_OVERLAP',JSON_OBJECT('legacy',true),NOW())
                    """);
            statement.executeUpdate("""
                    INSERT INTO course(id,owner_id,name,color) VALUES (97001,97001,'Legacy','#4765BC')
                    """);
            statement.executeUpdate("""
                    INSERT INTO academic_task(id,owner_id,course_id,title,type,deadline_at,estimated_minutes,
                    remaining_minutes,importance_tenths) VALUES (97001,97001,97001,'A','OTHER','2099-01-01',60,60,10)
                    """);
            statement.executeUpdate("""
                    INSERT INTO weekly_study_plan(id,owner_id,week_start,created_at,updated_at) VALUES
                    (97001,97001,'2026-12-14',NOW(),NOW())
                    """);
            statement.executeUpdate("""
                    INSERT INTO plan_revision(id,owner_id,plan_id,revision_no,state,source,
                    input_version,cutoff_at,created_at,rules_version,zone_id) VALUES
                    (97001,97001,97001,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')
                    """);
            statement.executeUpdate("""
                    INSERT INTO study_session(id,owner_id,plan_id,created_at) VALUES (97001,97001,97001,NOW())
                    """);
            statement.executeUpdate("""
                    INSERT INTO plan_session(id,owner_id,plan_id,revision_id,logical_session_id,task_id,
                    start_at,end_at,pinned,source,created_at) VALUES
                    (97001,97001,97001,97001,97001,97001,'2026-12-14 09:00:00','2026-12-14 10:00:00',
                    false,'RULE_BASED',NOW())
                    """);
            Flyway.configure().dataSource(url, user, password).load().migrate();
            try (var rows = statement.executeQuery("SELECT COUNT(*) FROM app_user WHERE id IN (97001,97002)")) {
                rows.next();
                assertThat(rows.getInt(1)).isEqualTo(2);
            }
            try (var rows = statement.executeQuery("""
                    SELECT busy_block_id, allocation_id, action, JSON_EXTRACT(details_json,'$.legacy')
                    FROM manual_override_audit WHERE id=97001
                    """)) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getLong(1)).isEqualTo(97001L);
                assertThat(rows.getObject(2)).isNull();
                assertThat(rows.getString(3)).isEqualTo("BUSY_BLOCK_OVERLAP");
                assertThat(rows.getString(4)).isEqualTo("true");
            }
            String audit = """
                    INSERT INTO manual_override_audit
                    (owner_id,actor_id,busy_block_id,allocation_id,action,details_json,created_at) VALUES
                    """;
            String valid = "(97001,97001,NULL,97001,'SESSION_BUSY_OVERRIDE',JSON_OBJECT(),NOW())";
            assertThat(statement.executeUpdate(audit + valid)).isEqualTo(1);
            assertThatThrownBy(() -> statement.executeUpdate(audit + valid)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(audit
                    + "(97002,97002,NULL,97001,'SESSION_BUSY_OVERRIDE',JSON_OBJECT(),NOW())"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(audit
                    + "(97001,97001,97001,NULL,'SESSION_BUSY_OVERRIDE',JSON_OBJECT(),NOW())"))
                    .isInstanceOf(SQLException.class);
        }
    }
}
