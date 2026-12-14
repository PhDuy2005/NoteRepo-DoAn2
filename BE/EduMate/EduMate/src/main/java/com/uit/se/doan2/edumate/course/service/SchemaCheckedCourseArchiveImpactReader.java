package com.uit.se.doan2.edumate.course.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.repository.CourseArchiveImpactRepository;

@Service
public class SchemaCheckedCourseArchiveImpactReader implements CourseArchiveImpactReader {
    private final CourseArchiveImpactRepository schema;

    public SchemaCheckedCourseArchiveImpactReader(CourseArchiveImpactRepository schema) {
        this.schema = schema;
    }

    @Override
    public Dependencies read(long ownerId, long courseId) {
        int presentTables = schema.countTaskAndSessionTables();
        if (presentTables != 0) {
            throw new AppException(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_IMPACT_UNAVAILABLE",
                    "Task and session impact integration is pending");
        }
        return new Dependencies(List.of(), List.of(), List.of(), false);
    }
}
