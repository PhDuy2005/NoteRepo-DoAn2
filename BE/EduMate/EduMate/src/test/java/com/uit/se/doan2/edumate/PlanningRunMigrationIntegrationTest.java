package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;

class PlanningRunMigrationIntegrationTest {
    private static final String LEGACY_POLICY = """
            {"strategy":"WORKFLOW","acceptedAt":"2026-12-14T00:00:00Z",
             "computeDeadline":"2026-12-14T00:00:55Z","executionDeadline":"2026-12-14T00:01:00Z",
             "repairCap":3,"provider":"fixture","model":"fixture-model","routeIdentity":"fixture-route",
             "promptVersion":"w6-v1","promptHash":"fixture-hash","rulesVersion":"W5-1"}
            """;
    private static final String LEGACY_AGENT_POLICY = LEGACY_POLICY.replace("WORKFLOW", "SINGLE_AGENT")
            .replace("\"rulesVersion\":\"W5-1\"}", "\"rulesVersion\":\"W5-1\","
                    + "\"agentPolicy\":{\"version\":\"w6.3-v1\",\"maxSteps\":12,\"maxOutputTokens\":4096,"
                    + "\"maxToolBytes\":65536,\"maxHistoryBytes\":262144,\"maxResponseBytes\":262144,"
                    + "\"maxAllocations\":336,\"maxCandidates\":4,\"repeatThreshold\":3,\"cycleRepetitions\":2}}");
    @Test
    void upgradesV7WithRowsAndEnforcesOwnerKeys() throws Exception {
        String url = System.getenv("W6_UPGRADE_DB_URL");
        Assumptions.assumeTrue(url != null, "Dedicated empty upgrade catalog not supplied");
        String user = System.getenv("DB_USERNAME"), password = System.getenv("DB_PASSWORD");
        if (!IsolatedTestDatasource.isAllowed(url) || !url.contains("/app_test")) {
            throw new IllegalStateException("Unsafe");
        }
        try (var connection = DriverManager.getConnection(url, user, password);
                var statement = connection.createStatement()) {
            IsolatedTestDatasource.verify(
                    url, url, connection.getMetaData().getURL(), connection.getCatalog());
            try (var rows =
                    statement.executeQuery(
                            "SELECT COUNT(*) FROM information_schema.tables WHERE"
                                    + " table_schema='app_test'")) {
                rows.next();
                if (rows.getInt(1) != 0) {
                    throw new IllegalStateException("Upgrade catalog must be empty");
                }
            }
        }
        Flyway.configure().dataSource(url, user, password).target("7").load().migrate();
        try (var c = DriverManager.getConnection(url, user, password);
                var s = c.createStatement()) {
            s.executeUpdate(
                    "INSERT INTO app_user(id,username,password_hash,created_at,updated_at) VALUES"
                            + " (99001,'w6_upgrade','x',NOW(),NOW())");
            s.executeUpdate(
                    "INSERT INTO"
                        + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                        + " VALUES (99001,'Test','UTC',60,180,'ANY',0,NOW(),NOW())");
        }
        Flyway.configure().dataSource(url, user, password).target("8").load().migrate();
        try (var c = DriverManager.getConnection(url, user, password);
                var s = c.createStatement()) {
            s.executeUpdate("INSERT INTO weekly_study_plan(id,owner_id,week_start,created_at,updated_at)"
                    + " VALUES (99001,99001,'2026-12-14',NOW(),NOW())");
            s.executeUpdate("INSERT INTO plan_revision(id,owner_id,plan_id,revision_no,state,source,"
                    + "input_version,cutoff_at,created_at,rules_version,zone_id) VALUES"
                    + " (99001,99001,99001,1,'DRAFT','GENERATE',0,NOW(),NOW(),'W5-1','UTC')");
            s.executeUpdate("INSERT INTO planning_run(owner_id,week_start,idempotency_key,status,"
                    + "deadline_at,created_at,updated_at) VALUES"
                    + " (99001,'2026-12-14','legacy-queued','QUEUED',NOW(),NOW(),NOW()),"
                    + " (99001,'2026-12-14','legacy-running','RUNNING',NOW(),NOW(),NOW()),"
                    + " (99001,'2026-12-14','legacy-done','SUCCEEDED',NOW(),NOW(),NOW())");
            s.executeUpdate("UPDATE planning_run SET revision_id=99001 WHERE idempotency_key='legacy-done'");
        }
        Flyway.configure().dataSource(url, user, password).target("9").load().migrate();
        String priorPolicy;
        String priorReceipt;
        try (var c = DriverManager.getConnection(url, user, password);
                var s = c.createStatement()) {
            try (var r = s.executeQuery("SELECT COUNT(*) FROM flyway_schema_history"
                    + " WHERE version='7.1' AND success=1")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getInt(1)).isEqualTo(1);
            }
            s.executeUpdate("UPDATE planning_run SET policy_json=JSON_OBJECT('strategy','DETERMINISTIC'),"
                    + " terminal_json=JSON_OBJECT('outcome','SUCCESS') WHERE idempotency_key='legacy-done'");
            try (var r = s.executeQuery("SELECT policy_json, terminal_json FROM planning_run"
                    + " WHERE idempotency_key='legacy-done'")) {
                assertThat(r.next()).isTrue();
                priorPolicy = r.getString(1);
                priorReceipt = r.getString(2);
            }
            insertHistoricalPolicy(c, "historical-v9", LEGACY_POLICY);
        }
        Flyway.configure().dataSource(url, user, password).load().migrate();
        try (var c = DriverManager.getConnection(url, user, password);
                var s = c.createStatement()) {
            insertHistoricalPolicy(c, "historical-v10", LEGACY_AGENT_POLICY);
            verifyHistoricalPolicy(s, "historical-v9", PlanningStrategyType.WORKFLOW);
            verifyHistoricalPolicy(s, "historical-v10", PlanningStrategyType.SINGLE_AGENT);
            try (var r = s.executeQuery("SELECT username FROM app_user WHERE id=99001")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isEqualTo("w6_upgrade");
            }
            try (var r = s.executeQuery("SELECT idempotency_key,status,error_code,terminal_json"
                    + " FROM planning_run ORDER BY id")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(2)).isEqualTo("FAILED");
                assertThat(r.getString(3)).isEqualTo("POLICY_UNAVAILABLE");
                assertThat(r.getString(4)).contains("POLICY_UNAVAILABLE");
                assertThat(r.next()).isTrue();
                assertThat(r.getString(2)).isEqualTo("FAILED");
                assertThat(r.next()).isTrue();
                assertThat(r.getString(2)).isEqualTo("SUCCEEDED");
                assertThat(r.getString(4)).isEqualTo(priorReceipt);
            }
            try (var r = s.executeQuery("SELECT policy_json FROM planning_run WHERE idempotency_key='legacy-done'")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isEqualTo(priorPolicy);
            }
            try (var r = s.executeQuery("SELECT revision_id FROM planning_run"
                    + " WHERE idempotency_key='legacy-done'")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getLong(1)).isEqualTo(99001);
            }
            try (var r = s.executeQuery("SELECT COUNT(*) FROM planning_run WHERE trace_correlation_id IS NOT NULL")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getInt(1)).isZero();
            }
            String insert =
                    "INSERT INTO"
                        + " planning_run(owner_id,week_start,idempotency_key,status,deadline_at,created_at,updated_at)"
                        + " VALUES (99001,'2026-12-14','same','QUEUED',NOW(),NOW(),NOW())";
            s.executeUpdate(insert);
            assertThatThrownBy(() -> s.executeUpdate(insert)).isInstanceOf(SQLException.class);
            try (var r = s.executeQuery("SELECT COUNT(*) FROM planning_queue_lock WHERE id=1")) {
                r.next();
                assertThat(r.getInt(1)).isEqualTo(1);
            }
        }
    }

    private static void insertHistoricalPolicy(java.sql.Connection connection, String key, String policy)
            throws SQLException {
        try (var statement = connection.prepareStatement("INSERT INTO planning_run"
                + "(owner_id,week_start,idempotency_key,status,deadline_at,created_at,updated_at,policy_json)"
                + " VALUES(99001,'2026-12-14',?,'SUCCEEDED',NOW(),NOW(),NOW(),?)")) {
            statement.setString(1, key);
            statement.setString(2, policy);
            statement.executeUpdate();
        }
    }

    private static void verifyHistoricalPolicy(java.sql.Statement statement, String key, PlanningStrategyType type)
            throws SQLException {
        try (var rows = statement.executeQuery("SELECT policy_json FROM planning_run WHERE idempotency_key='"
                + key + "'")) {
            assertThat(rows.next()).isTrue();
            var policy = JsonMapper.builder().findAndAddModules().build()
                    .readValue(rows.getString(1), PlanningRunPolicy.class);
            assertThat(policy.strategy()).isEqualTo(type);
            assertThat(policy.repairCap()).isEqualTo(3);
            if (type == PlanningStrategyType.SINGLE_AGENT) {
                assertThat(policy.agentPolicy()).isEqualTo(PlanningRunPolicy.AgentPolicy.current());
            } else {
                assertThat(policy.agentPolicy()).isNull();
            }
            assertThat(policy.multiAgentPolicy()).isNull();
        }
    }
}
