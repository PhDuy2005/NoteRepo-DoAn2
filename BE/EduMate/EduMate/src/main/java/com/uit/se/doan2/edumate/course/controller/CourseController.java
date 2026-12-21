package com.uit.se.doan2.edumate.course.controller;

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

import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.course.service.CourseService.Result;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/courses")
@PreAuthorize("hasRole('USER')")
public class CourseController {
    private final CourseService service;
    private final com.uit.se.doan2.edumate.planning.service.ArchivePreparationService preparation;

    public CourseController(
            CourseService service,
            com.uit.se.doan2.edumate.planning.service.ArchivePreparationService preparation) {
        this.service = service;
        this.preparation = preparation;
    }

    @GetMapping
    public ResponseEntity<Object> list(
            @AuthenticationPrincipal CurrentUser user,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived) {
        return response(service.list(user.id(), page, size, archived));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> get(
            @AuthenticationPrincipal CurrentUser user, @PathVariable("id") long id) {
        return response(service.get(user.id(), id));
    }

    @PostMapping
    public ResponseEntity<Object> create(
            @AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return response(service.create(user.id(), key, body));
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

    @GetMapping("/{id}/archive-impact")
    public ResponseEntity<Object> archiveImpact(
            @AuthenticationPrincipal CurrentUser user, @PathVariable("id") long id) {
        return response(service.archiveImpact(user.id(), id));
    }

    @PostMapping("/{id}/archive-plan-drafts")
    public ResponseEntity<Object> archiveDrafts(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable("id") long id,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestBody Map<String, Object> body) {
        var result = preparation.prepare(user.id(), id, match, body);
        return response(new Result(200, result.inputVersion(), result));
    }

    @PostMapping("/{id}/archive-and-apply")
    public ResponseEntity<Object> archiveAndApply(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable("id") long id,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody
                    com.uit.se.doan2.edumate.planning.service.ArchivePreparationService.Confirmation
                            body) {
        var result = preparation.archiveAndApply(user.id(), id, match, key, body);
        return response(new Result(200, result.inputVersion(), result));
    }

    @PostMapping("/{id}/archive")
    public ResponseEntity<Object> archive(
            @AuthenticationPrincipal CurrentUser user,
            @PathVariable("id") long id,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return response(service.archive(user.id(), id, match, key, body));
    }

    private ResponseEntity<Object> response(Result result) {
        return ResponseEntity.status(result.status())
                .cacheControl(CacheControl.noStore())
                .header("X-Input-Version", String.valueOf(result.version()))
                .body(result.body());
    }
}
