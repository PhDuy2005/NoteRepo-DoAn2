package com.uit.se.doan2.edumate.course.service;

import java.time.Instant;

public interface CourseTaskArchiveCommand {
  void archiveUnfinished(long ownerId, long courseId, Instant now);
}
