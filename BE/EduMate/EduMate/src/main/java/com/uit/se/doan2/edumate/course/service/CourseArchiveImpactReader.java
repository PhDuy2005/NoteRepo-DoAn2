package com.uit.se.doan2.edumate.course.service;

import java.util.List;

public interface CourseArchiveImpactReader {
    record Dependencies(List<Long> linkedTaskIds, List<Long> affectedTaskIds,
            List<Long> affectedSessionIds, boolean blocked) { }

    Dependencies read(long ownerId, long courseId);
}
