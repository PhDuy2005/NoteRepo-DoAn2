package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.course.service.CourseArchiveDependencyProvider;
import com.uit.se.doan2.edumate.course.service.CourseArchiveImpactReader.Dependencies;
import com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository;

/** Read-only W5 adapter; integrated archive requires the atomic archive/apply workflow. */
@Component
public final class SessionCourseArchiveAdapter implements CourseArchiveDependencyProvider {
  private final PlanningSessionImpactRepository sessions;
  private final Clock clock;
  private final boolean archiveApplyEnabled;

  public SessionCourseArchiveAdapter(PlanningSessionImpactRepository sessions, Clock clock) {
    this(sessions, clock, false);
  }

  @org.springframework.beans.factory.annotation.Autowired
  public SessionCourseArchiveAdapter(
      PlanningSessionImpactRepository sessions,
      Clock clock,
      @org.springframework.beans.factory.annotation.Value(
              "${edumate.planning.archive-apply-enabled:false}")
          boolean archiveApplyEnabled) {
    this.sessions = sessions;
    this.clock = clock;
    this.archiveApplyEnabled = archiveApplyEnabled;
  }

  @Override
  public Module module() {
    return Module.SESSION;
  }

  @Override
  public boolean supportsIntegratedArchive() {
    return archiveApplyEnabled;
  }

  @Override
  public Dependencies read(long ownerId, long courseId) {
    Instant now = clock.instant();
    var linked = sessions.activeForCourse(ownerId, courseId);
    var affected =
        linked.stream().filter(s -> s.getEndAt().isAfter(now)).map(s -> s.getId()).toList();
    // W6 must apply a confirmed revision atomically before any future allocation can be removed.
    return new Dependencies(List.of(), List.of(), affected, !affected.isEmpty());
  }
}
