package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class ProgressMigrationIntegrationTest {
    @Test
    void preservesV2AccountV10ScheduleAndV13LedgerThenAddsSnapshot() throws SQLException {
        String url = System.getenv("W8_UPGRADE_DB_URL");
        Assumptions.assumeTrue(url != null, "Dedicated empty W8 upgrade catalog not supplied");
        if (!IsolatedTestDatasource.isAllowed(url) || !url.contains("/app_test")) {
            throw new IllegalStateException("Expected isolated app_test catalog");
        }
        var config = Flyway.configure()
                .dataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        try (var connection = DriverManager.getConnection(url,
                System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
                var statement = connection.createStatement()) {
            IsolatedTestDatasource.verify(url, url, connection.getMetaData().getURL(), connection.getCatalog());
            try (var tables = statement.executeQuery("""
                SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'app_test'
                """)) {
                assertThat(tables.next()).isTrue();
                assertThat(tables.getInt(1)).as("Upgrade requires an empty catalog").isZero();
            }
            config.target("2").load().migrate();
            statement.executeUpdate("""
                INSERT INTO app_user(id,username,password_hash,created_at,updated_at)
                VALUES (99101,'w8-legacy','fixture',NOW(),NOW())
                """);
            config.target("10").load().migrate();
            seedSchedule(statement);
            config.target("13").load().migrate();
            verifyLedger(statement);
            config.target(MigrationVersion.LATEST).load().migrate();
            verifySnapshotUpgrade(statement);
        }
    }

    private static void seedSchedule(Statement statement) throws SQLException {
        statement.executeUpdate("""
            INSERT INTO student_profile(user_id,full_name,zone_id,target_session_minutes,
              max_daily_minutes,preferred_period,input_version,created_at,updated_at)
            VALUES (99101,'Simulated learner','UTC',60,180,'ANY',0,NOW(),NOW())
            """);
        statement.executeUpdate("""
            INSERT INTO course(id,owner_id,name,color) VALUES (99101,99101,'Simulated course','#4765BC')
            """);
        statement.executeUpdate("""
            INSERT INTO academic_task(id,owner_id,course_id,title,type,deadline_at,estimated_minutes,
              remaining_minutes,importance_tenths)
            VALUES (99101,99101,99101,'Simulated task','OTHER','2027-01-01',60,60,10)
            """);
        statement.executeUpdate("""
            INSERT INTO weekly_study_plan(id,owner_id,week_start,created_at,updated_at)
            VALUES (99101,99101,'2026-12-14',NOW(),NOW())
            """);
        statement.executeUpdate("""
            INSERT INTO plan_revision(id,owner_id,plan_id,revision_no,state,source,input_version,
              cutoff_at,created_at,applied_at,rules_version,zone_id)
            VALUES (99101,99101,99101,1,'ACTIVE','GENERATE',0,
              '2026-12-14 08:00:00','2026-12-14 08:00:00','2026-12-14 08:00:00','v1','UTC')
            """);
        statement.executeUpdate("UPDATE weekly_study_plan SET active_revision_id=99101 WHERE id=99101");
        statement.executeUpdate("""
            INSERT INTO study_session(id,owner_id,plan_id,created_at)
            VALUES (99101,99101,99101,NOW()),(99102,99101,99101,NOW())
            """);
        statement.executeUpdate("""
            INSERT INTO plan_session(id,owner_id,plan_id,revision_id,logical_session_id,task_id,
              start_at,end_at,pinned,source,created_at)
            VALUES (99101,99101,99101,99101,99101,99101,'2026-12-14 09:00:00','2026-12-14 10:00:00',
                false,'RULE_BASED',NOW()),
              (99102,99101,99101,99101,99102,99101,'2026-12-14 10:00:00','2026-12-14 11:00:00',
                false,'RULE_BASED',NOW())
            """);
    }

    private static void verifyLedger(Statement statement) throws SQLException {
        try (var rows = statement.executeQuery("""
            SELECT u.username,p.active_revision_id,a.remaining_minutes
            FROM app_user u JOIN weekly_study_plan p ON p.owner_id=u.id
            JOIN academic_task a ON a.owner_id=u.id WHERE u.id=99101
            """)) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString(1)).isEqualTo("w8-legacy");
            assertThat(rows.getLong(2)).isEqualTo(99101);
            assertThat(rows.getInt(3)).isEqualTo(60);
        }
        String insert = """
            INSERT INTO session_check_in(owner_id,plan_id,logical_session_id,executed_allocation_id,outcome,
              actual_minutes,credited_minutes,remaining_before,remaining_after,recorded_at) VALUES
            """;
        assertThatThrownBy(() -> statement.executeUpdate(
                insert + "(99101,99101,99102,99101,'COMPLETED',60,60,60,0,NOW())"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> statement.executeUpdate(
                insert + "(99101,99101,99102,99102,'PARTIALLY_COMPLETED',12,13,60,47,NOW())"))
                .isInstanceOf(SQLException.class);
        String valid = insert + "(99101,99101,99101,99101,'COMPLETED',60,60,60,0,NOW())";
        assertThat(statement.executeUpdate(valid)).isEqualTo(1);
        assertThatThrownBy(() -> statement.executeUpdate(valid)).isInstanceOf(SQLException.class);
    }

    private static void verifySnapshotUpgrade(Statement statement) throws SQLException {
        try (var rows = statement.executeQuery("""
            SELECT actual_minutes, credited_minutes, remaining_after, input_version,
              ledger_version, reported_remaining_minutes
            FROM session_check_in WHERE owner_id=99101 AND logical_session_id=99101
            """)) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(60);
            assertThat(rows.getInt(2)).isEqualTo(60);
            assertThat(rows.getInt(3)).isZero();
            assertThat(rows.getLong(4)).isZero();
            assertThat(rows.getLong(5)).isZero();
            assertThat(rows.getObject(6)).isNull();
        }
        String insertSnapshot = """
            INSERT INTO weekly_progress_snapshot(owner_id,plan_id,as_of,ledger_version,snapshot_json)
            VALUES (99101,99101,'2026-12-21 00:00:00',0,'{}')
            """;
        assertThat(statement.executeUpdate(insertSnapshot)).isEqualTo(1);
        assertThatThrownBy(() -> statement.executeUpdate(insertSnapshot)).isInstanceOf(SQLException.class);
    }
}
