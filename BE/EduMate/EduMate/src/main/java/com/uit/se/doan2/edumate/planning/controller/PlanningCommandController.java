package com.uit.se.doan2.edumate.planning.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/plans/{planId}/revisions/{revisionId}")
@PreAuthorize("hasRole('USER')")
public class PlanningCommandController {
    private final PlanningCommandService service;

    public PlanningCommandController(PlanningCommandService service) {
        this.service = service;
    }

    @PostMapping("/apply")
    public ResponseEntity<Object> apply(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable("planId") long plan,
            @PathVariable("revisionId") long revision,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.apply(user.id(), plan, revision, match, key));
    }

    @PostMapping("/discard")
    public ResponseEntity<Void> discard(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable("planId") long plan,
            @PathVariable("revisionId") long revision,
            @RequestHeader(value = "If-Match", required = false) String match) {
        service.discard(user.id(), plan, revision, match);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
