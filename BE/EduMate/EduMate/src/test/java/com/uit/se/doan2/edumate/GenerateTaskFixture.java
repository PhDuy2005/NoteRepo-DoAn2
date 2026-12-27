package com.uit.se.doan2.edumate;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.jdbc.core.JdbcTemplate;

final class GenerateTaskFixture {
    private GenerateTaskFixture() {}

    static void seed(JdbcTemplate jdbc, long owner, Instant deadline) {
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, "Simulated task", Timestamp.from(deadline));
    }
}
