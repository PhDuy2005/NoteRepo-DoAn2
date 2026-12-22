package com.uit.se.doan2.edumate.progress.controller;

import java.time.LocalDate;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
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
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.progress.service.CheckInInput;
import com.uit.se.doan2.edumate.progress.service.CheckInService;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressService;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('USER')")
public class ProgressController {
    private final CheckInService checkIns;
    private final WeeklyProgressService progress;

    public ProgressController(CheckInService checkIns, WeeklyProgressService progress) {
        this.checkIns = checkIns;
        this.progress = progress;
    }

    @PostMapping("/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/check-in")
    public ResponseEntity<Object> checkIn(@AuthenticationPrincipal CurrentUser user,
            @PathVariable(name = "planId") long planId,
            @PathVariable(name = "revisionId") long revisionId,
            @PathVariable(name = "logicalSessionId") long logicalId,
            @RequestHeader(name = "If-Match", required = false) String match,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody JsonNode input) {
        var receipt = checkIns.record(new CheckInService.Target(user.id(), planId, revisionId, logicalId),
                match, key, CheckInInput.parse(input));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .header("X-Input-Version", String.valueOf(receipt.inputVersion())).body(receipt);
    }

    @GetMapping("/weeks/{weekStart}/progress")
    public ResponseEntity<Object> progress(@AuthenticationPrincipal CurrentUser user,
            @PathVariable(name = "weekStart") LocalDate weekStart) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(progress.read(user.id(), weekStart));
    }
}
