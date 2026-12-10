# 05 — User module: service, DTO and REST endpoints

[Entry point](BOILERPLATE.md) | [Security](06-security.md)

## Endpoint contract

| Method / path | Authorization | Input | Output |
|---|---|---|---|
| POST `/api/v1/auth/register` | Public | RegisterRequest | 201 UserResponse |
| POST `/api/v1/auth/login` | Public | LoginRequest | 200 LoginResponse |
| GET `/api/v1/auth/account` | Authenticated | — | 200 UserResponse |
| POST `/api/v1/auth/logout` | Authenticated | — | 204, empty |
| GET `/api/v1/users` | ADMIN | page, size | 200 PageResponse<UserResponse> |
| GET `/api/v1/users/{id}` | ADMIN | positive Long | 200 UserResponse |
| PATCH `/api/v1/users/{id}/status` | ADMIN | UpdateUserStatusRequest | 200 UserResponse |

Auth endpoints use `Cache-Control: no-store`. No roles, enabled, passwordHash or tokenVersion in client registration. Unknown properties rejected. No password reset/change, refresh or arbitrary role mutation in baseline. Future extensions require separate contract and negative tests. Any normal authenticated account can read only its own `/auth/account`; `/users/{id}` remains admin-only even for self.

## DTOs (one file per record; add imports/package and safe redacted toString)

```java
public record RegisterRequest(
        @NotBlank @Size(max = 100) String username,
        @NotBlank @Size(min = 12, max = 72) String password,
        @NotBlank @Size(min = 12, max = 72) String confirmPassword) { }

public record LoginRequest(
        @NotBlank @Size(max = 100) String username,
        @NotBlank @Size(max = 72) String password) { }

public record UpdateUserStatusRequest(@NotNull Boolean enabled) { }

public record UserResponse(Long id, String username, boolean enabled,
                           List<String> roles, Instant createdAt, Instant updatedAt) { }

public record LoginResponse(String accessToken, String tokenType,
                            long expiresIn, UserResponse user) { }
```

`@Size` is a character-count guard; enforce UTF-8 byte length <=72 before BCrypt for both registration/login; enforce 12-character minimum on new passwords; never trim or lower-case password. Override sensitive record `toString()` to return fixed redacted text. Role output is sorted canonical code strings, e.g. `["USER"]`. `expiresIn` seconds, tokenType `Bearer`. For invalid login credential shape that reaches service return generic 401; malformed JSON / DTO-level validation 400. Do not reveal whether an account exists or is disabled in login.

Example registration:

```json
{"username":"demo_user","password":"a-local-only-example-password","confirmPassword":"a-local-only-example-password"}
```

Example response (illustrative token placeholder):

```json
{"accessToken":"<signed-token>","tokenType":"Bearer","expiresIn":900,"user":{"id":1,"username":"demo_user","enabled":true,"roles":["USER"],"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"}}
```

## Service contracts

`UserService` dependencies: UserRepository, RoleRepository, PasswordEncoder. `AuthService` dependencies: UserRepository, UserService, PasswordEncoder, JwtTokenService. `JwtTokenService` only crypto/config. Security live lookup uses repository directly in a transactional component or a separate account lookup service, never invokes AuthService. Constructor injection.

`UserService` public methods:

- `register(RegisterRequest)`: transactional. Normalize/validate username, validate new password and confirmation, reject duplicate, load USER role (missing seed = internal failure), BCrypt encode, create User with USER only, `saveAndFlush`, map response. Translate only named unique username constraint to 409. Do not accept role input.
- `getAccount(Long id)`: read transaction, fetch roles, if no longer exists/disabled return 401. `toResponse(User)` maps all safe fields with sorted roles.
- `list(int page, int size)`: `@PreAuthorize("hasRole('ADMIN')")`, read transaction, enforce 03 bounds, return PageResponse. `getById(Long id)` same authorization; missing 404.
- `setEnabled(Long id, boolean enabled)`: `@PreAuthorize("hasRole('ADMIN')")`, write transaction, lock target row, reject every account having ADMIN (403, even self), call `setEnabled`, flush for updated timestamp, map response. Prevents last-admin lockout in the minimal baseline. Only non-admin status management is supported.

`AuthService.login(LoginRequest)`: transactional read, normalize username; use repository role fetch. Compare password using BCrypt; use one valid BCrypt dummy hash generated once at startup for absent users (no fast username-existence path). Perform password comparison before enabled check, generic 401 if invalid, absent or disabled. Rate limit at ingress in production; no password/token logging. Create JWT from the snapshot id and tokenVersion observed in the same transaction. A concurrent status/revocation change can invalidate a just-issued token, which is safe. Return LoginResponse; no refresh token. Do not implement naive lockout that permits denial of service.

`AuthService.logout(CurrentUser principal)`: transactional, lock user by ID, reject missing/disabled account as 401; if persisted version differs from the authenticated version, return 401 (or equivalent denial); otherwise call `revokeTokens()`. Successful response 204. This is **all-session logout**, not just revocation of one token.

Representative source fragments (complete error helpers, mapping, imports and constructors):

```java
@Transactional
public UserResponse register(RegisterRequest request) {
    String username = normalizeUsername(request.username());
    validateNewPassword(request.password(), request.confirmPassword());
    if (userRepository.existsByUsername(username)) {
        throw usernameTaken();
    }
    Role role = roleRepository.findByCode(RoleCode.USER).orElseThrow();
    User user = new User(username, passwordEncoder.encode(request.password()), role);
    return toResponse(saveUniqueUser(user));
}

@Transactional(readOnly = true)
public LoginResponse login(LoginRequest request) {
    String username = normalizeLoginUsername(request.username());
    validateLoginPasswordBytes(request.password());
    Optional<User> found = userRepository.findByUsername(username);
    String hash = found.map(User::getPasswordHash).orElse(dummyHash);
    boolean matches = passwordEncoder.matches(request.password(), hash);
    User user = found.orElse(null);
    if (!matches || user == null || !user.isEnabled()) {
        throw invalidCredentials();
    }
    String token = jwtTokenService.issue(user.getId(), user.getTokenVersion());
    return new LoginResponse(token, "Bearer", jwtTokenService.expiresIn(),
            userService.toResponse(user));
}
```

If normalization for login fails, return generic 401 and keep dummy comparison for syntactically valid unknown accounts. `normalizeUsername` = strip, lowercase Locale.ROOT, ASCII regex in 04; use a single helper for bootstrap and registration. Use `@Service`, `@Transactional` from Spring, not servlet-related return types. Missing roles/config is a server invariant failure, not a 404.

## Controller templates

```java
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserService userService;
    private final AuthService authService;

    public AuthController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(userService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.login(request));
    }

    @GetMapping("/account")
    public ResponseEntity<UserResponse> account(@AuthenticationPrincipal CurrentUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(userService.getAccount(principal.id()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal CurrentUser principal) {
        authService.logout(principal);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
```

`UserController` under `/api/v1/users`: constructor injection of UserService, class-level `@PreAuthorize("hasRole('ADMIN')")` plus service-level policy. `GET` list uses `@RequestParam(defaultValue="0") @Min(0) int page`, size default 20 and @Min(1) @Max(100); `GET /{id}` and `PATCH /{id}/status` use `@Positive @PathVariable Long id`, latter `@Valid @RequestBody UpdateUserStatusRequest`. Delegate only; validate with MVC method validation and service guard. Return direct DTOs. Do not introduce controller access to repository or entity.
