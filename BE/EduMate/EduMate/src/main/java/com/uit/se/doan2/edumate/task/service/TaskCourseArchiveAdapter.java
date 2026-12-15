package com.uit.se.doan2.edumate.task.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.course.service.CourseArchiveDependencyProvider;
import com.uit.se.doan2.edumate.course.service.CourseArchiveImpactReader.Dependencies;
import com.uit.se.doan2.edumate.task.domain.AcademicTask;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

@Component
public class TaskCourseArchiveAdapter implements CourseArchiveDependencyProvider {
  private final AcademicTaskRepository tasks;

  public TaskCourseArchiveAdapter(AcademicTaskRepository tasks) {
    this.tasks = tasks;
  }

  @Override
  public Module module() {
    return Module.TASK;
  }

  @Override
  public Dependencies read(long ownerId, long courseId) {
    List<AcademicTask> linked = tasks.findByOwnerIdAndCourseId(ownerId, courseId);
    return new Dependencies(
        linked.stream().map(AcademicTask::getId).toList(),
        linked.stream()
            .filter(t -> t.getCompletedAt() == null && t.getArchivedAt() == null)
            .map(AcademicTask::getId)
            .toList(),
        List.of(),
        false);
  }
}
