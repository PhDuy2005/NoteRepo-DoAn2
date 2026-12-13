# 02 — Architecture and coding conventions

[Entry point](BOILERPLATE.md) | [Common API](03-common-api.md)

## Canonical generated tree

```text
backend/
├── build.gradle.kts
├── settings.gradle.kts
├── gradlew / gradlew.bat
├── gradle/wrapper/                # jar + properties
├── compose.yaml
├── .env.example / .gitignore / .editorconfig
├── README.md
├── config/
│   ├── checkstyle/checkstyle.xml
│   └── pmd/ruleset.xml
├── .github/workflows/ci.yml
└── src/
    ├── main/
    │   ├── java/com/example/backend/
    │   │   ├── BackendApplication.java
    │   │   ├── config/
    │   │   │   └── SecurityConfiguration.java
    │   │   ├── common/
    │   │   │   ├── contract/PageResponse.java
    │   │   │   ├── error/{ApiError,AppException,GlobalExceptionHandler,SecurityErrorWriter}.java
    │   │   │   └── filter/RequestIdFilter.java
    │   │   ├── security/
    │   │   │   ├── JwtProperties.java
    │   │   │   ├── JwtTokenService.java
    │   │   │   ├── LiveUserJwtConverter.java
    │   │   │   └── CurrentUser.java
    │   │   └── user/
    │   │       ├── controller/{AuthController,UserController}.java
    │   │       ├── domain/
    │   │       │   ├── entity/{User,Role,RoleCode}.java
    │   │       │   └── dto/
    │   │       │       ├── request/{RegisterRequest,LoginRequest,UpdateUserStatusRequest}.java
    │   │       │       └── response/{UserResponse,LoginResponse}.java
    │   │       ├── repository/{UserRepository,RoleRepository}.java
    │   │       └── service/{UserService,AuthService,AdminBootstrapService}.java
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/{V1__create_users_and_roles,V2__seed_roles}.sql
    └── test/
        ├── java/com/example/backend/  # mirrors source packages
        └── resources/application-test.yml
```

Braces in this tree mean separate files, not literal filenames. Additional small classes such as `AccountSnapshot`, `UsernameNormalizer`, `BootstrapRunner` are allowed under the owning module; do not create layers without responsibilities. For a new business module copy the `user` feature structure, not its authentication logic.

## Layer responsibilities

| Layer | Owns | Never does |
|---|---|---|
| Controller | routes, @Valid, HTTP status, principal forwarding | query DB, hash password, implement business rules |
| Service | use cases, policy, authorization, transaction boundaries, mapping | servlet response manipulation, return JPA entities to clients |
| Repository | typed JPA queries, paging, locking | HTTP, role assignment or business decisions |
| Entity | persistent state and invariants, explicit domain methods | controller imports, response serialization, reading SecurityContext |
| DTO | immutable request/response shape and validation | persistence annotations, password hash exposure |
| Security/config | auth filter chain, token verification, principal adapter | embedding project domain business logic in filter |
| Common | genuinely cross-cutting error, contract, trace | misc dumping ground, feature-to-feature circular dependencies |

Dependencies: HTTP -> controller -> service -> repository -> DB. Service maps entity -> response DTO before transaction closes. `security` may use a narrowly scoped user account lookup service/repository; never make that lookup depend on the token service. Keep `JwtTokenService` independent of repository. Cross-feature calls via public service contracts, not foreign controller/repository. Avoid cyclic bean dependencies. Prefer concrete service class; add interface only for meaningful polymorphism or a boundary.

## Rules

- Package all lowercase; `domain.dto.request` / `domain.dto.response`, never `DTOs` or uppercase package components. Classes PascalCase, members camelCase, constants UPPER_SNAKE_CASE. Name by use case (`register`, `findByUsername`, `setEnabled`), not `handleDoSomething`.
- Four spaces, no tabs, UTF-8, final newline, 120-character line max (package/import/URL exceptions). Explicit imports; standard Java imports then third-party then project imports, alphabetically inside each group, static group first if present. Consistency with actual Checkstyle config is authoritative.
- Prefer constructor injection, private final dependencies, one top-level class per file, explicit visibility, braces for all control statements. No field injection, wildcard imports, meaningless `catch (Exception)` or `System.out` in app code.
- Lombok may generate boilerplate such as `@RequiredArgsConstructor` for constructor injection, `@Getter` for ordinary accessors, and `@Builder` when it fits the existing backend conventions; manual builders are also fine. Keep domain state changes in explicit methods, and make builder-based creation preserve constructor/factory/domain invariants. For JPA entities, provide a protected no-argument constructor (explicitly or with `@NoArgsConstructor(access = AccessLevel.PROTECTED)`); never use `@Data`, `@Setter` on the whole entity, or generated `toString`/`equals`/`hashCode` across relationships. Review any generated method that could expose credentials or traverse lazy associations.
- DTO records are preferred. Sensitive request records must override `toString()` to redact passwords, and login response records must redact tokens. Never log entire request or authorization header even with redacted `toString`.
- JPA: lazy relationships, explicit fetch plan for role reads; no `CascadeType.REMOVE` on shared roles. DB constraints are authoritative. Avoid returning managed entities from controllers; no open-session-in-view.
- `@Transactional` on public service write use cases, `readOnly=true` for queries, not on controllers. Do not rely on self-invocation for transaction/security proxies. Lock where required by 04–06; no unbounded DB lists; page size capped at 100.
- Prefer `Instant` UTC, injectable `Clock` when testing time logic. SQL names snake_case, versioned Flyway migrations never edited once applied. Use `@Enumerated(EnumType.STRING)` for role codes. Do not log secrets, hashes or raw tokens.
- Unit tests follow Arrange–Act–Assert, use descriptive method names (`registerAssignsUserRole`), mirror packages; tests must assert observable behavior, not merely status 200.

`.editorconfig` minimum:

```ini
root = true
[*]
charset = utf-8
end_of_line = lf
insert_final_newline = true
trim_trailing_whitespace = true
[*.java]
indent_style = space
indent_size = 4
max_line_length = 120
[*.{yml,yaml}]
indent_style = space
indent_size = 2
```

## Adding a feature (example: product)

Create `product/domain/entity/Product`, `product/domain/dto/request/CreateProductRequest`, `product/domain/dto/response/ProductResponse`, `product/repository/ProductRepository`, `product/service/ProductService`, `product/controller/ProductController`. Add an additive `V3__create_products.sql` migration (or next available version). Controller validates request and delegates; service checks domain permission, maps DTO in transaction; repository extends `JpaRepository<Product, Long>`; entity maps SQL. Add authorization tests for ownership and role; not every authenticated user may access arbitrary objects. No new global config unless truly shared.
