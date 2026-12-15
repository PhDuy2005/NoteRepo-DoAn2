package com.uit.se.doan2.edumate.task.service;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.course.service.CourseTaskArchiveCommand;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Component
public class TaskCourseArchiveCommand implements CourseTaskArchiveCommand {
  private final AcademicTaskRepository tasks;

  public TaskCourseArchiveCommand(AcademicTaskRepository tasks) {
    this.tasks = tasks;
  }

  @Override
  public void archiveUnfinished(long ownerId, long courseId, Instant now) {
    tasks.findByOwnerIdAndCourseId(ownerId, courseId).stream()
        .filter(t -> t.getCompletedAt() == null && t.getArchivedAt() == null)
        .forEach(t -> t.archive(now));
  }
}
