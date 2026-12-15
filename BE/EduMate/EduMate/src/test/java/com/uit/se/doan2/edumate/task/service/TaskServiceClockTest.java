package com.uit.se.doan2.edumate.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.domain.entity.Course;
import com.uit.se.doan2.edumate.course.repository.CourseRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.task.domain.AcademicTask;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

class TaskServiceClockTest {
    private static final String INPUT_ZERO = "\"input-0\"";
    private static final Instant NOW = Instant.parse("2027-01-01T12:00:00Z");
    private final AcademicTaskRepository tasks = mock(AcademicTaskRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final StudentProfileRepository profiles = mock(StudentProfileRepository.class);
    private final CommandReceiptRepository receipts = mock(CommandReceiptRepository.class);
    private final ObjectMapper mapper = JsonMapper.builder().build();
    private TaskService service;

    @BeforeEach
    void setup() {
        service = new TaskService(tasks, courses, profiles, receipts, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
        StudentProfile profile = mock(StudentProfile.class);
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(profiles.findById(1L)).thenReturn(Optional.of(profile));
        when(courses.findByOwnerIdAndId(1L, 2L)).thenReturn(Optional.of(mock(Course.class)));
        when(tasks.saveAndFlush(any(AcademicTask.class))).thenAnswer(invocation -> {
            AcademicTask task = invocation.getArgument(0);
            ReflectionTestUtils.setField(task, "id", 3L);
            return task;
        });
    }

    @Test
    void deadlineBeforeAndEqualClockAreRejectedButOffsetFutureIsAccepted() {
        assertThatThrownBy(() -> service.create(1, INPUT_ZERO, "before", input("2027-01-01T11:59:59Z")))
                .isInstanceOf(AppException.class).hasMessage("Request validation failed");
        assertThatThrownBy(() -> service.create(1, INPUT_ZERO, "equal", input("2027-01-01T19:00:00+07:00")))
                .isInstanceOf(AppException.class).hasMessage("Request validation failed");
        TaskService.Result result = service.create(1, INPUT_ZERO, "future",
                input("2027-01-01T19:00:00.000001+07:00"));
        assertThat(result.status()).isEqualTo(201);
        TaskService.Dto dto = (TaskService.Dto) result.body();
        assertThat(dto.deadlineAt()).isEqualTo(NOW.plusNanos(1000));
        assertThat(dto.status()).isEqualTo("PENDING");
    }

    @Test
    void overdueTaskCanChangeOtherFieldsButChangedPastDeadlineIsRejected() {
        AcademicTask task = new AcademicTask(1, 2, "Original", "PROJECT", NOW.minusSeconds(60), 90, (byte) 35);
        ReflectionTestUtils.setField(task, "id", 3L);
        when(tasks.findByOwnerIdAndId(1L, 3L)).thenReturn(Optional.of(task));
        TaskService.Dto updated = (TaskService.Dto) service.patch(1, 3, INPUT_ZERO, "title",
                Map.of("title", "Revised")).body();
        assertThat(updated.title()).isEqualTo("Revised");
        assertThat(updated.status()).isEqualTo("OVERDUE");
        assertThat(updated.deadlineAt()).isEqualTo(NOW.minusSeconds(60));
        assertThatThrownBy(() -> service.patch(1, 3, INPUT_ZERO, "past",
                Map.of("deadlineAt", NOW.minusSeconds(1).toString())))
                .isInstanceOf(AppException.class).hasMessage("Request validation failed");
        assertThat(task.getDeadlineAt()).isEqualTo(NOW.minusSeconds(60));
    }

    @Test
    void missingProfilePreventsResourceAccess() {
        when(profiles.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(1, 3)).isInstanceOf(AppException.class).hasMessage("PROFILE_REQUIRED");
    }

    private Map<String, Object> input(String deadline) {
        return Map.of("courseId", 2, "title", "Task", "type", "PROJECT", "deadlineAt", deadline,
                "estimatedMinutes", 90, "importance", 3.5);
    }
}
