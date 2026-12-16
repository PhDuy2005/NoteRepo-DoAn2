package com.uit.se.doan2.edumate.course.service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseArchiveDependencyProvider.Module;

@Service
public class ProviderCourseArchiveImpactReader implements CourseArchiveImpactReader {
    private final List<CourseArchiveDependencyProvider> providers;
    private final Map<Module, String> states;

    public ProviderCourseArchiveImpactReader(List<CourseArchiveDependencyProvider> providers,
            @Value("${edumate.course.archive-impact.task:}") String taskState,
            @Value("${edumate.course.archive-impact.session:}") String sessionState) {
        this.providers = providers;
        this.states = new EnumMap<>(Module.class);
        states.put(Module.TASK, taskState);
        states.put(Module.SESSION, sessionState);
    }

    @Override
    public Dependencies read(long ownerId, long courseId) {
        try {
            Map<Module, CourseArchiveDependencyProvider> integrated = registeredProviders();
            List<Long> linked = new ArrayList<>();
            List<Long> tasks = new ArrayList<>();
            List<Long> sessions = new ArrayList<>();
            boolean blocked = false;
            for (Module module : Module.values()) {
                CourseArchiveDependencyProvider provider = configuredProvider(module, integrated);
                if (provider == null) {
                    continue;
                }
                Dependencies result = provider.read(ownerId, courseId);
                validate(result);
                linked.addAll(result.linkedTaskIds());
                tasks.addAll(result.affectedTaskIds());
                sessions.addAll(result.affectedSessionIds());
                blocked |= result.blocked();
            }
            return new Dependencies(List.copyOf(linked), List.copyOf(tasks), List.copyOf(sessions), blocked);
        } catch (RuntimeException exception) {
            throw unavailable();
        }
    }

    private Map<Module, CourseArchiveDependencyProvider> registeredProviders() {
        Map<Module, CourseArchiveDependencyProvider> integrated = new EnumMap<>(Module.class);
        for (CourseArchiveDependencyProvider provider : providers) {
            if (provider == null) {
                throw unavailable();
            }
            Module module = provider.module();
            if (module == null || integrated.putIfAbsent(module, provider) != null) {
                throw unavailable();
            }
        }
        return integrated;
    }

    private CourseArchiveDependencyProvider configuredProvider(Module module,
            Map<Module, CourseArchiveDependencyProvider> integrated) {
        String state = states.get(module);
        CourseArchiveDependencyProvider provider = integrated.get(module);
        if ("NOT_IMPLEMENTED".equals(state) && provider == null) {
            return null;
        }
        if (isReadOnlySession(state, module, provider)) {
            return provider;
        }
        if (!"INTEGRATED".equals(state) || provider == null || !provider.supportsIntegratedArchive()) {
            throw unavailable();
        }
        return provider;
    }

    private boolean isReadOnlySession(String state, Module module, CourseArchiveDependencyProvider provider) {
        return "READ_ONLY".equals(state) && module == Module.SESSION && provider != null;
    }

    private boolean valid(List<Long> ids) {
        return ids != null && ids.stream().allMatch(id -> id != null && id > 0);
    }

    private void validate(Dependencies result) {
        if (result == null || !valid(result.linkedTaskIds()) || !valid(result.affectedTaskIds())
                || !valid(result.affectedSessionIds())) {
            throw unavailable();
        }
    }

    private AppException unavailable() {
        return new AppException(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_IMPACT_UNAVAILABLE",
                "Course archive impact is unavailable");
    }
}
