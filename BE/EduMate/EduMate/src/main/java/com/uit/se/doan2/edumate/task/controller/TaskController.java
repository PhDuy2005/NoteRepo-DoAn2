package com.uit.se.doan2.edumate.task.controller;

import java.time.Instant;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.task.service.TaskService;
import com.uit.se.doan2.edumate.task.service.TaskService.Result;

@RestController
@RequestMapping("/api/v1/tasks")
@PreAuthorize("hasRole('USER')")
public class TaskController {
  private final TaskService service;

  public TaskController(TaskService service) {
    this.service = service;
  }

  @GetMapping
  public ResponseEntity<Object> list(
      @AuthenticationPrincipal CurrentUser user,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size,
      @RequestParam(name = "archived", defaultValue = "false") boolean archived,
      @RequestParam(name = "courseId", required = false) Long courseId,
      @RequestParam(name = "status", required = false) String status,
      @RequestParam(name = "deadlineFrom", required = false) Instant deadlineFrom,
      @RequestParam(name = "deadlineTo", required = false) Instant deadlineTo) {
    return response(
        service.list(user.id(), page, size, archived, courseId, status, deadlineFrom, deadlineTo));
  }

  @GetMapping("/{id}")
  public ResponseEntity<Object> get(
      @AuthenticationPrincipal CurrentUser user, @PathVariable("id") long id) {
    return response(service.get(user.id(), id));
  }

  @GetMapping("/{id}/archive-impact")
  public ResponseEntity<Object> impact(
      @AuthenticationPrincipal CurrentUser user, @PathVariable("id") long id) {
    return response(service.impact(user.id(), id));
  }

  @PostMapping
  public ResponseEntity<Object> create(
      @AuthenticationPrincipal CurrentUser user,
      @RequestHeader(value = "If-Match", required = false) String match,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody Map<String, Object> body) {
    return response(service.create(user.id(), match, key, body));
  }

  @PatchMapping("/{id}")
  public ResponseEntity<Object> patch(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable("id") long id,
      @RequestHeader(value = "If-Match", required = false) String match,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody Map<String, Object> body) {
    return response(service.patch(user.id(), id, match, key, body));
  }

  @PostMapping("/{id}/complete")
  public ResponseEntity<Object> complete(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable("id") long id,
      @RequestHeader(value = "If-Match", required = false) String match,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody Map<String, Object> body) {
    return response(service.command(user.id(), id, match, key, body, false));
  }

  @PostMapping("/{id}/archive")
  public ResponseEntity<Object> archive(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable("id") long id,
      @RequestHeader(value = "If-Match", required = false) String match,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @RequestBody Map<String, Object> body) {
    return response(service.command(user.id(), id, match, key, body, true));
  }

  private ResponseEntity<Object> response(Result result) {
    return ResponseEntity.status(result.status())
        .cacheControl(CacheControl.noStore())
        .header("X-Input-Version", String.valueOf(result.version()))
        .body(result.body());
  }
}
