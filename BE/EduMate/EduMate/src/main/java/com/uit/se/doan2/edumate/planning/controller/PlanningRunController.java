package com.uit.se.doan2.edumate.planning.controller;

import java.net.URI;
import java.time.LocalDate;

import org.springframework.http.CacheControl;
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

import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/planning-runs")
@PreAuthorize("hasRole('USER')")
public class PlanningRunController {
    private final PlanningRunService service;

    public PlanningRunController(PlanningRunService service) {
        this.service = service;
    }

    public record CreateRequest(LocalDate weekStart) {}

    @PostMapping
    public ResponseEntity<Object> create(
            @AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody CreateRequest body) {
        var result = service.create(user.id(), body.weekStart(), key);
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
}
