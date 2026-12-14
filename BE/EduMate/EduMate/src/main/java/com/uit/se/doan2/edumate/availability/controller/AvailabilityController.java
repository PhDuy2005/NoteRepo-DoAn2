package com.uit.se.doan2.edumate.availability.controller;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.availability.service.AvailabilityService;
import com.uit.se.doan2.edumate.availability.service.AvailabilityService.Result;
import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/availability")
@PreAuthorize("hasRole('USER')")
public class AvailabilityController {
    private final AvailabilityService service;
    public AvailabilityController(AvailabilityService service) {
        this.service = service;
    }

    @GetMapping("/blocks")
    public ResponseEntity<Object> blocks(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(name = "weekStart", required = false) LocalDate weekStart) {
        return response(service.list(user.id(), weekStart));
    }
    @GetMapping("/slots")
    public ResponseEntity<Object> slots(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(name = "weekStart", required = false) LocalDate weekStart) {
        return response(service.slots(user.id(), weekStart));
    }
    @PostMapping("/blocks")
    public ResponseEntity<Object> create(@AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return response(service.mutate(user.id(), "POST", null, match, key, body));
    }
    @PatchMapping("/blocks/{id}")
    public ResponseEntity<Object> patch(@AuthenticationPrincipal CurrentUser user, @PathVariable(name = "id") Long id,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return response(service.mutate(user.id(), "PATCH", id, match, key, body));
    }
    @DeleteMapping("/blocks/{id}")
    public ResponseEntity<Object> delete(@AuthenticationPrincipal CurrentUser user, @PathVariable(name = "id") Long id,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return response(service.mutate(user.id(), "DELETE", id, match, key, null));
    }
    private ResponseEntity<Object> response(Result result) {
        return ResponseEntity.status(result.status()).cacheControl(CacheControl.noStore())
                .header("X-Input-Version", String.valueOf(result.version())).body(result.body());
    }
}
