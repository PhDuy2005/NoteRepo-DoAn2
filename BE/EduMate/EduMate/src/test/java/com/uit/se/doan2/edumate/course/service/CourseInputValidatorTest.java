package com.uit.se.doan2.edumate.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.common.error.AppException;

class CourseInputValidatorTest {
    private static final String DEFAULT_TEST_COLOR = "#AABBCC";
    private static final String COURSE_NAME = "Name";
    private static final String COURSE_CODE = "code";

    @Test
    void validatesTrimmedNameAndOptionalTextBoundaries() {
        assertThatThrownBy(() -> CourseInputValidator.create(courseBody(" ", "", "", DEFAULT_TEST_COLOR)))
                .isInstanceOf(AppException.class);
        assertThat(CourseInputValidator.create(courseBody(" x ", null, null, DEFAULT_TEST_COLOR)).name())
                .isEqualTo("x");
        assertThat(CourseInputValidator.create(courseBody("n".repeat(160), "c".repeat(32),
                "i".repeat(120), "#aAbBcC")).name()).hasSize(160);
        assertThat(CourseInputValidator.create(courseBody(COURSE_NAME, "c".repeat(32),
                "i".repeat(120), DEFAULT_TEST_COLOR)).code()).hasSize(32);
        assertThat(CourseInputValidator.create(courseBody(COURSE_NAME, null,
                "i".repeat(120), DEFAULT_TEST_COLOR)).instructor()).hasSize(120);
        assertInvalid(courseBody("n".repeat(161), null, null, DEFAULT_TEST_COLOR));
        assertInvalid(courseBody(COURSE_NAME, "c".repeat(33), null, DEFAULT_TEST_COLOR));
        assertInvalid(courseBody(COURSE_NAME, null, "i".repeat(121), DEFAULT_TEST_COLOR));
    }

    @Test
    void rejectsMalformedColorsAndUnknownInput() {
        for (String color : new String[] {"blue", "#12345", "#1234567", "#12GG56", "123456"}) {
            assertInvalid(courseBody(COURSE_NAME, null, null, color));
        }
        Map<String, Object> withOwner = courseBody(COURSE_NAME, null, null, "#123456");
        withOwner.put("ownerId", 10);
        assertThatThrownBy(() -> CourseInputValidator.create(withOwner)).isInstanceOf(AppException.class);
    }

    @Test
    void patchDistinguishesOmissionFromNullAndTrimsFingerprintFields() {
        Map<String, Object> emptyCode = new HashMap<>();
        emptyCode.put(COURSE_CODE, "   ");
        Map<String, Object> normalized = CourseInputValidator.patch(emptyCode);
        assertThat(normalized).containsEntry(COURSE_CODE, null);
        Map<String, Object> removeCode = new HashMap<>();
        removeCode.put(COURSE_CODE, null);
        assertThat(CourseInputValidator.patch(removeCode)).containsKey(COURSE_CODE);
        assertThat(CourseInputValidator.patch(Map.of(CourseInputValidator.NAME, "  " + COURSE_NAME + "  ")))
                .containsExactly(Map.entry(CourseInputValidator.NAME, COURSE_NAME));
        assertThatThrownBy(() -> CourseInputValidator.patch(Map.of(CourseInputValidator.NAME, "  ")))
                .isInstanceOf(AppException.class);
    }

    private Map<String, Object> courseBody(String name, String code, String instructor, String color) {
        Map<String, Object> body = new HashMap<>();
        body.put(CourseInputValidator.NAME, name);
        body.put(CourseInputValidator.CODE, code);
        body.put(CourseInputValidator.INSTRUCTOR, instructor);
        body.put(CourseInputValidator.COLOR, color);
        return body;
    }

    private void assertInvalid(Map<String, Object> body) {
        assertThatThrownBy(() -> CourseInputValidator.create(body)).isInstanceOf(AppException.class);
    }
}
