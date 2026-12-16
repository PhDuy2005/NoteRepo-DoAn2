package com.uit.se.doan2.edumate.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseArchiveDependencyProvider.Module;
import com.uit.se.doan2.edumate.course.service.CourseArchiveImpactReader.Dependencies;

class ProviderCourseArchiveImpactReaderTest {
    private static final String NOT_IMPLEMENTED = "NOT_IMPLEMENTED";
    private static final String INTEGRATED = "INTEGRATED";
    private static final Dependencies EMPTY = new Dependencies(List.of(), List.of(), List.of(), false);

    @Test
    void readOnlySessionIsReadButCannotBeEnabledAsIntegrated() {
        CourseArchiveDependencyProvider session = new CourseArchiveDependencyProvider() {
            @Override public Module module() {
                return Module.SESSION;
            }
            @Override public boolean supportsIntegratedArchive() {
                return false;
            }
            @Override public Dependencies read(long owner, long course) {
                return new Dependencies(List.of(), List.of(), List.of(42L), true);
            }
        };
        assertThat(reader(List.of(session), NOT_IMPLEMENTED, "READ_ONLY").read(1, 2).blocked()).isTrue();
        assertUnavailable(reader(List.of(session), NOT_IMPLEMENTED, INTEGRATED));
        assertUnavailable(reader(List.of(), NOT_IMPLEMENTED, "READ_ONLY"));
    }

    @Test
    void explicitUnimplementedAndIntegratedEmptyRemainAvailable() {
        assertThat(reader(List.of(), NOT_IMPLEMENTED, NOT_IMPLEMENTED).read(1, 2)).isEqualTo(EMPTY);
        assertThat(reader(List.of(provider(Module.TASK, EMPTY)), INTEGRATED, NOT_IMPLEMENTED)
                .read(1, 2)).isEqualTo(EMPTY);
    }

    @Test
    void providersReceiveOwnerAndCourseAndCombineResults() {
        CourseArchiveDependencyProvider ownerScoped = new CourseArchiveDependencyProvider() {
            @Override public Module module() {
                return Module.TASK;
            }
            @Override public Dependencies read(long ownerId, long courseId) {
                return ownerId == 10 && courseId == 20
                        ? new Dependencies(List.of(30L), List.of(30L), List.of(), false) : EMPTY;
            }
        };
        var instance = reader(List.of(ownerScoped, provider(Module.SESSION,
                new Dependencies(List.of(), List.of(), List.of(40L), true))), INTEGRATED, INTEGRATED);
        assertThat(instance.read(10, 20)).isEqualTo(
                new Dependencies(List.of(30L), List.of(30L), List.of(40L), true));
        assertThat(instance.read(11, 20).linkedTaskIds()).isEmpty();
        assertThat(instance.read(10, 21).linkedTaskIds()).isEmpty();
    }

    @Test
    void misconfigurationMissingAndDuplicateProvidersFailClosed() {
        var task = provider(Module.TASK, EMPTY);
        assertUnavailable(reader(List.of(), INTEGRATED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(task), NOT_IMPLEMENTED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(task, task), INTEGRATED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(), "", NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(), "INVALID", NOT_IMPLEMENTED));
    }

    @Test
    void providerFailureAndMalformedResultsFailClosed() {
        CourseArchiveDependencyProvider failing = new CourseArchiveDependencyProvider() {
            @Override public Module module() {
                return Module.TASK;
            }
            @Override public Dependencies read(long ownerId, long courseId) {
                throw new IllegalStateException("unavailable");
            }
        };
        assertUnavailable(reader(List.of(failing), INTEGRATED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(provider(Module.TASK, null)), INTEGRATED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(provider(Module.TASK,
                new Dependencies(null, List.of(), List.of(), false))), INTEGRATED, NOT_IMPLEMENTED));
        assertUnavailable(reader(List.of(provider(Module.TASK,
                new Dependencies(List.of(-1L), List.of(), List.of(), false))), INTEGRATED, NOT_IMPLEMENTED));
    }

    private ProviderCourseArchiveImpactReader reader(List<CourseArchiveDependencyProvider> providers,
            String task, String session) {
        return new ProviderCourseArchiveImpactReader(providers, task, session);
    }

    private CourseArchiveDependencyProvider provider(Module module, Dependencies result) {
        return new CourseArchiveDependencyProvider() {
            @Override public Module module() {
                return module;
            }
            @Override public Dependencies read(long ownerId, long courseId) {
                return result;
            }
        };
    }

    private void assertUnavailable(ProviderCourseArchiveImpactReader instance) {
        assertThatThrownBy(() -> instance.read(1, 2)).isInstanceOf(AppException.class)
                .hasMessageContaining("Course archive impact is unavailable")
                .satisfies(exception -> {
                    AppException appException = (AppException) exception;
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(appException.getCode()).isEqualTo("ARCHIVE_IMPACT_UNAVAILABLE");
                });
    }
}
