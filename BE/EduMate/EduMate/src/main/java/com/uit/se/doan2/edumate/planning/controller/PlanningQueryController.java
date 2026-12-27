package com.uit.se.doan2.edumate.planning.controller;

import java.time.LocalDate;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('USER')")
public class PlanningQueryController {
  private final PlanningQueryService service;

  public PlanningQueryController(PlanningQueryService service) {
    this.service = service;
  }

  @GetMapping("/weeks/{weekStart}/plan")
  public ResponseEntity<Object> week(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable(name = "weekStart") LocalDate weekStart) {
    return response(service.week(user.id(), weekStart));
  }

  @GetMapping("/plans/{planId}/revisions/{revisionId}")
  public ResponseEntity<Object> revision(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable(name = "planId") long planId,
      @PathVariable(name = "revisionId") long revisionId) {
    return response(service.revision(user.id(), planId, revisionId));
  }

  @GetMapping("/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation")
  public ResponseEntity<Object> explanation(@AuthenticationPrincipal CurrentUser user,
      @PathVariable(name = "planId") long planId,
      @PathVariable(name = "revisionId") long revisionId,
      @PathVariable(name = "logicalSessionId") long logicalSessionId) {
    return response(service.explanation(user.id(), planId, revisionId, logicalSessionId));
  }

  @GetMapping("/plans/{planId}/revisions")
  public ResponseEntity<Object> history(@AuthenticationPrincipal CurrentUser user,
      @PathVariable(name = "planId") long planId, @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "10") int size) {
    return response(service.history(user.id(), planId, page, size));
  }

  private ResponseEntity<Object> response(PlanningQueryService.Result result) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .header("X-Input-Version", String.valueOf(result.version()))
        .body(result.body());
  }
}
