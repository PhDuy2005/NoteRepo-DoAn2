package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class PlanningMigrationIntegrationTest {
  @Test
  void upgradesV6AndEnforcesOwnershipPointersAndStableSessionConstraints() throws Exception {
    String url = System.getenv("W5_UPGRADE_DB_URL");
    Assumptions.assumeTrue(url != null, "Dedicated empty upgrade catalog not supplied");
    String user = System.getenv("DB_USERNAME");
    String password = System.getenv("DB_PASSWORD");
    if (!IsolatedTestDatasource.isAllowed(url) || !url.contains("/app_test")) {
      throw new IllegalStateException("Upgrade requires isolated app_test catalog");
    }
    try (var connection = DriverManager.getConnection(url, user, password)) {
      IsolatedTestDatasource.verify(
          url, url, connection.getMetaData().getURL(), connection.getCatalog());
      try (var statement = connection.createStatement();
          var rows =
              statement.executeQuery(
                  "SELECT COUNT(*) FROM information_schema.tables "
                      + "WHERE table_schema = 'app_test'")) {
        rows.next();
        if (rows.getInt(1) != 0) {
          throw new IllegalStateException("Upgrade catalog must be empty");
        }
      }
    }
    Flyway.configure().dataSource(url, user, password).target("6").load().migrate();
    try (var connection = DriverManager.getConnection(url, user, password);
        var stmt = connection.createStatement()) {
      stmt.executeUpdate(
          "INSERT INTO app_user(id,username,password_hash,created_at,updated_at) VALUES "
              + "(99001,'w5_a','x',NOW(),NOW()),(99002,'w5_b','x',NOW(),NOW())");
      stmt.executeUpdate(
          "INSERT INTO student_profile(user_id,full_name,zone_id,target_session_minutes,"
              + "max_daily_minutes,preferred_period,input_version,created_at,updated_at) VALUES "
              + "(99001,'A','UTC',60,180,'ANY',0,NOW(),NOW()),"
              + "(99002,'B','UTC',60,180,'ANY',0,NOW(),NOW())");
      stmt.executeUpdate(
          "INSERT INTO course(id,owner_id,name,color) VALUES (99001,99001,'Legacy','#4765BC')");
    }
    Flyway.configure().dataSource(url, user, password).load().migrate();
    try (var connection = DriverManager.getConnection(url, user, password);
        var stmt = connection.createStatement()) {
      try (var rows = stmt.executeQuery("SELECT name FROM course WHERE id=99001")) {
        assertThat(rows.next()).isTrue();
        assertThat(rows.getString(1)).isEqualTo("Legacy");
      }
      stmt.executeUpdate(
          "INSERT INTO weekly_study_plan(id,owner_id,week_start,created_at,updated_at) VALUES "
              + "(99001,99001,'2026-12-14',NOW(),NOW()),(99002,99002,'2026-12-14',NOW(),NOW())");
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "INSERT INTO weekly_study_plan(owner_id,week_start,created_at,updated_at)"
                          + " VALUES (99001,'2026-12-14',NOW(),NOW())"))
          .isInstanceOf(SQLException.class);
      stmt.executeUpdate(
          "INSERT INTO plan_revision(id,owner_id,plan_id,revision_no,state,source,"
              + "input_version,cutoff_at,created_at,rules_version,zone_id) VALUES "
              + "(99001,99001,99001,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')");
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "INSERT INTO plan_revision(owner_id,plan_id,revision_no,state,source,"
                          + "input_version,cutoff_at,created_at,rules_version,zone_id) VALUES "
                          + "(99001,99001,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')"))
          .isInstanceOf(SQLException.class);
      stmt.executeUpdate(
          "INSERT INTO study_session(id,owner_id,plan_id,created_at) VALUES"
              + " (99001,99001,99001,NOW())");
      stmt.executeUpdate(
          "INSERT INTO course(id,owner_id,name,color) VALUES (99002,99002,'Other','#4765BC')");
      stmt.executeUpdate(
          "INSERT INTO"
              + " academic_task(id,owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
              + " VALUES (99001,99001,99001,'A','OTHER','2099-01-01',60,60,10),"
              + "(99002,99002,99002,'B','OTHER','2099-01-01',60,60,10)");
      String allocation =
          "INSERT INTO plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,"
              + "start_at,end_at,pinned,source,created_at) VALUES ";
      String valid =
          "(99001,99001,99001,99001,99001,'2026-12-14 09:00:00','2026-12-14"
              + " 10:00:00',false,'RULE_BASED',NOW())";
      stmt.executeUpdate(allocation + valid);
      assertThatThrownBy(() -> stmt.executeUpdate(allocation + valid))
          .isInstanceOf(SQLException.class);
      stmt.executeUpdate(
          "INSERT INTO study_session(id,owner_id,plan_id,created_at) VALUES"
              + " (99002,99001,99001,NOW())");
      String crossOwnerTask =
          "(99001,99001,99001,99002,99002,'2026-12-14 09:00:00',"
              + "'2026-12-14 10:00:00',false,'RULE_BASED',NOW())";
      assertThatThrownBy(() -> stmt.executeUpdate(allocation + crossOwnerTask))
          .isInstanceOf(SQLException.class);
      stmt.executeUpdate("UPDATE weekly_study_plan SET draft_revision_id=99001 WHERE id=99001");
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "UPDATE weekly_study_plan SET draft_revision_id=99001 WHERE id=99002"))
          .isInstanceOf(SQLException.class);
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "INSERT INTO study_session(owner_id,plan_id,created_at)"
                          + " VALUES (99002,99001,NOW())"))
          .isInstanceOf(SQLException.class);
    }
  }
}
