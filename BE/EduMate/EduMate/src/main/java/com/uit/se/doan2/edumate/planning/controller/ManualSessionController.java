package com.uit.se.doan2.edumate.planning.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Result;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/plans/{planId}/revisions/{revisionId}/sessions")
@PreAuthorize("hasRole('USER')")
public class ManualSessionController {
    private final ManualSessionService service;

    public ManualSessionController(ManualSessionService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Result> add(@AuthenticationPrincipal CurrentUser user,
            @PathVariable("planId") long plan, @PathVariable("revisionId") long revision,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key, @RequestBody Input input) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(service.edit(user.id(), plan, revision, null, match, key, Action.ADD, input));
    }

    @PatchMapping("/{logicalSessionId}")
    public ResponseEntity<Result> edit(@AuthenticationPrincipal CurrentUser user,
            @PathVariable("planId") long plan, @PathVariable("revisionId") long revision,
            @PathVariable("logicalSessionId") long session,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key, @RequestBody Input input) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.edit(user.id(), plan, revision, session, match, key, Action.EDIT, input));
    }

    @DeleteMapping("/{logicalSessionId}")
    public ResponseEntity<Result> remove(@AuthenticationPrincipal CurrentUser user,
            @PathVariable("planId") long plan, @PathVariable("revisionId") long revision,
            @PathVariable("logicalSessionId") long session,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.edit(user.id(), plan, revision, session, match, key, Action.REMOVE, null));
    }
}
