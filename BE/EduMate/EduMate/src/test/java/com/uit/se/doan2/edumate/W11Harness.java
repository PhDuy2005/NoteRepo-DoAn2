package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.uit.se.doan2.edumate.W11Fixtures.Case;
import com.uit.se.doan2.edumate.availability.service.AvailabilityService;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.profile.domain.dto.request.CreateProfileRequest;
import com.uit.se.doan2.edumate.profile.service.ProfileService;
import com.uit.se.doan2.edumate.task.service.TaskService;

abstract class W11Harness {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final tools.jackson.databind.ObjectMapper JSON = new tools.jackson.databind.ObjectMapper();

    @Autowired JdbcTemplate jdbc;
    @Autowired ProfileService profiles;
    @Autowired AvailabilityService availability;
    @Autowired CourseService courses;
    @Autowired TaskService tasks;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired DeterministicPlanningStrategy strategy;
    @Autowired PlanningQueryService queries;
    @Autowired MockMvc mvc;
    @Autowired jakarta.persistence.EntityManager em;
    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "w11_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> System.getenv("DB_PASSWORD"));
    }

    static Path save(String file, Object data) throws Exception {
        var path = Path.of(System.getenv("W11_DIR"), file);
        return Files.write(path, JSON.writeValueAsBytes(data), StandardOpenOption.CREATE_NEW);
    }

    long owner(String name, int cap, Instant now) {
        var ts = java.sql.Timestamp.from(now);
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", name, "disabled-fixture", ts, ts);
        long id = jdbc.queryForObject("select last_insert_id()", Long.class);
        profiles.create(id, "profile", new CreateProfileRequest(Map.of("fullName", name,
                "maxDailyMinutes", cap, "sleepStartMinute", 1320, "wakeMinute", 480)));
        return id;
    }

    List<Long> seed(long owner, Case fixture, LocalDate week) {
        int n = 0;
        for (var b : fixture.input().blocks()) {
            var fields = new HashMap<String, Object>();
            fields.put("title", "Seminar " + n);
            fields.put("kind", b.weekly() ? "WEEKLY" : "ONE_OFF");
            fields.put(b.weekly() ? "weekday" : "localDate", b.weekly() ? b.day() : week.toString());
            fields.put("startMinute", b.start());
            fields.put("endMinute", b.end());
            try {
                availability.mutate(owner, "POST", null, null, "block-" + n, fields);
            } catch (AppException ex) {
                assertThat(ex.getCode()).isEqualTo("BUSY_CONFLICT");
                fields.put("confirmBusyOverlap", true);
                fields.put("confirmationFingerprint", ex.getDetails().get("confirmationFingerprint"));
                availability.mutate(owner, "POST", null, null, "confirm-" + n, fields);
            }
            n++;
        }
        var ids = new ArrayList<Long>();
        for (var task : fixture.input().tasks()) {
            var course = courses.create(owner, "course-" + task.id(),
                    Map.of("name", "Seminar " + task.id(), "color", "#4765BC"));
            long courseId = ((CourseService.CourseDto) course.body()).id();
            var result = tasks.create(owner, "\"input-" + course.version() + "\"", "task-" + task.id(),
                    Map.of("title", "Essay " + task.id(), "courseId", courseId, "type", "PROJECT",
                            "deadlineAt", week.atStartOfDay().plusMinutes(task.deadline())
                                    .atZone(ZONE).toInstant().toString(),
                            "importance", task.importance() / 10.0, "estimatedMinutes", task.effort()));
            ids.add(((TaskService.Dto) result.body()).id());
        }
        return ids;
    }

}
