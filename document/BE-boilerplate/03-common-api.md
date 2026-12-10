# 03 — Common components and REST contracts

[Entry point](BOILERPLATE.md) | [User domain](04-user-domain.md)

## HTTP conventions

Base `/api/v1`; plural resource names, HTTP verbs, JSON camelCase, timestamps ISO-8601 UTC. Successful responses are direct DTOs (not a generic double-wrapped `RestResponse`); create = 201, fetch = 200, update = 200, logout = 204 with empty body. All failures return one JSON shape, including Spring Security errors. `Content-Type: application/json`; error response has `Cache-Control: no-store` for auth routes. Do not include stack traces, DB messages, field values or request bodies.

```json
{
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "requestId": "f941a52c-f70e-49ad-b9c9-358aa25217d0",
  "fieldErrors": {"username": "must be between 3 and 50 characters"}
}
```

`ApiError` record `(String code, String message, String requestId, Map<String,String> fieldErrors)`; use `{}` when none, deterministic ordering on validation errors, one message per field. Use generic safe fixed messages. Validation uses Jakarta annotations; manual cross-field/business checks throw `AppException` with stable status/code/message. `GlobalExceptionHandler` maps:

| HTTP | code | condition |
|---|---|---|
| 400 | VALIDATION_FAILED | bean validation, invalid path/query, invalid JSON, unknown field |
| 400 | PASSWORD_INVALID | byte-length/confirmation/domain password check |
| 401 | INVALID_CREDENTIALS | wrong username/password, disabled login (same message) |
| 401 | UNAUTHENTICATED | missing, malformed, expired, revoked JWT or disabled account |
| 403 | ACCESS_DENIED | valid account lacking required authority / forbidden target |
| 404 | USER_NOT_FOUND | authorized admin requested absent account |
| 404 | RESOURCE_NOT_FOUND | missing route/resource |
| 405 | METHOD_NOT_ALLOWED | unsupported verb |
| 409 | USERNAME_TAKEN | unique username collision (specific constraint only) |
| 415 | UNSUPPORTED_MEDIA_TYPE | unsupported body type |
| 500 | INTERNAL_ERROR | unexpected failure, log only safe metadata with request ID |

Use explicit handler methods for validation (`MethodArgumentNotValidException`, `HandlerMethodValidationException`, `ConstraintViolationException`, malformed body/type mismatches), `AppException`, authentication/authorization exceptions, relevant Spring MVC exceptions and generic unexpected errors. Do not let generic handler convert security denial or routing errors to 500. The security filter chain uses `AuthenticationEntryPoint` and `AccessDeniedHandler` delegating to `SecurityErrorWriter` with same envelope; set `WWW-Authenticate: Bearer` on 401 for protected routes. Let resource server generate appropriate challenge or write a generic one without raw exception text. Avoid use of Jackson 2 imports for Boot 4 default Jackson 3; use injected compatible mapper (`tools.jackson.databind.ObjectMapper`) or supported MVC serialization. Verify actual runtime media types.

Example source fragment (agent completes imports/package and handler mappings):

```java
public record ApiError(String code, String message, String requestId,
                       Map<String, String> fieldErrors) { }

public class AppException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public AppException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
```

## Request ID

`RequestIdFilter` extends `OncePerRequestFilter`, runs before Spring Security as a servlet filter exactly once. Generate a fresh UUID on each request (ignore untrusted inbound IDs), store in request attribute and MDC `requestId`, set response `X-Request-Id`, remove MDC in `finally`. Error writer reads request attribute. Configure logging to include request ID; log method/path template, status, latency if needed; never log credentials, full query strings or personal data. Avoid double filter registration.

## Pagination

`PageResponse<T>` record `(List<T> items, int page, int size, long totalElements, int totalPages)`; zero-based index, default size 20, allowed 1..100, reject negative page and out-of-range size (400); stable order `id ASC`. `GET /users?page=0&size=20`; no arbitrary sort expression in baseline. Map Spring Data Page to DTO while transaction is open. Empty result is 200 with empty `items`. Avoid `Page` serialization leakage.

## Extension rules

No global response-body advice that accidentally wraps binary content, empty responses or security errors. If a legacy frontend requires an envelope, introduce a deliberate versioned contract and update every example and test. Error code is stable; message is for humans. Field and object access policies belong in service layer, not just DTO validation.
