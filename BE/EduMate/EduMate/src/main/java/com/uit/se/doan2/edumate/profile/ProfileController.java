package com.uit.se.doan2.edumate.profile;

import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/profile")
@PreAuthorize("hasRole('USER')")
public class ProfileController {
    private final ProfileService service;

    public ProfileController(ProfileService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ProfileService.Profile> get(@AuthenticationPrincipal CurrentUser user) {
        return respond(HttpStatus.OK, service.get(user.id()));
    }

    @PostMapping
    public ResponseEntity<ProfileService.Profile> create(@AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return respond(HttpStatus.CREATED, service.create(user.id(), key, body));
    }

    @PatchMapping
    public ResponseEntity<ProfileService.Profile> patch(@AuthenticationPrincipal CurrentUser user,
            @RequestHeader(value = "If-Match", required = false) String match,
            @RequestBody Map<String, Object> body) {
        return respond(HttpStatus.OK, service.patch(user.id(), match, body));
    }

    private ResponseEntity<ProfileService.Profile> respond(HttpStatus status, ProfileService.Profile profile) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .header("X-Input-Version", String.valueOf(profile.inputVersion())).body(profile);
    }
}
