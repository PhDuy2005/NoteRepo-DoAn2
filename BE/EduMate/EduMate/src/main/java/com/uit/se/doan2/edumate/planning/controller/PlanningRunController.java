package com.uit.se.doan2.edumate.planning.controller;

import java.net.URI;
import java.time.LocalDate;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/planning-runs")
@PreAuthorize("hasRole('USER')")
public class PlanningRunController {
    private final PlanningRunService service;
    private final PlanningRunEvents events;

    public PlanningRunController(PlanningRunService service, PlanningRunEvents events) {
        this.service = service;
        this.events = events;
    }

    public static class CreateRequest {
        private LocalDate weekStart;
        private String mode = "GENERATE";
        public LocalDate getWeekStart() {
            return weekStart;
        }
        public void setWeekStart(LocalDate weekStart) {
            this.weekStart = weekStart;
        }
        public String getMode() {
            return mode;
        }
        public void setMode(String mode) {
            this.mode = mode;
        }
    }

    @PostMapping
    public ResponseEntity<Object> create(
            @AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody CreateRequest body) {
        var result = service.create(user.id(), body.getWeekStart(), key, body.getMode());
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/planning-runs/" + result.runId()))
                .cacheControl(CacheControl.noStore())
                .body(result);
    }

    @GetMapping("/{runId}")
    public ResponseEntity<Object> get(
            @AuthenticationPrincipal CurrentUser user, @PathVariable("runId") long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.get(user.id(), id));
    }

    @GetMapping(path = "/{runId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events(
            @AuthenticationPrincipal CurrentUser user, @PathVariable("runId") long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no")
                .body(events.subscribe(user.id(), id));
    }
}
