# 04 — User domain and persistence

[Entry point](BOILERPLATE.md) | [User API](05-user-api.md)

## Schema (normative)

`V1__create_users_and_roles.sql`:

```sql
CREATE TABLE app_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    token_version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_app_user_username UNIQUE (username)
) ENGINE=InnoDB;

CREATE TABLE app_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(32) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_app_role_code UNIQUE (code)
) ENGINE=InnoDB;

CREATE TABLE user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES app_user(id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES app_role(id)
) ENGINE=InnoDB;
```

`V2__seed_roles.sql`:

```sql
INSERT INTO app_role (code) VALUES ('USER'), ('ADMIN');
```

Use `@Column(name=..., nullable=..., length=...)` consistent with SQL; `GenerationType.IDENTITY`, `Long` ID, `Instant` timestamps. Test MySQL schema validation and time roundtrip; adjust Hibernate temporal mapping explicitly if necessary without switching to `ddl-auto=update`. The normalized username is lowercase ASCII, trimmed, 3..50 chars, pattern `[a-z0-9][a-z0-9._-]{2,49}`. Password is never normalized. Normalize username before querying/saving, using `Locale.ROOT`. The uniqueness constraint handles concurrent requests. Use password hash column only, never a plaintext password or refresh token field.

## Entity skeletons (source fragments; add imports and package)

`RoleCode.java`:

```java
public enum RoleCode {
    USER, ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}
```

`Role.java` (explicit getters and protected no-arg constructor):

```java
@Entity
@Table(name = "app_role")
public class Role {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 32)
    private RoleCode code;

    protected Role() { }

    public Long getId() { return id; }
    public RoleCode getCode() { return code; }
}
```

`User.java` (complete fields + domain behavior; add getters and formatting per 02):

```java
@Entity
@Table(name = "app_user")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_role",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() { }

    public User(String username, String passwordHash, Role role) {
        this.username = Objects.requireNonNull(username);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        roles.add(Objects.requireNonNull(role));
    }

    public void revokeTokens() {
        tokenVersion = Math.incrementExact(tokenVersion);
    }

    public void setEnabled(boolean value) {
        if (enabled != value) {
            enabled = value;
            revokeTokens();
        }
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
```

Implement `getId`, `getUsername`, `getPasswordHash`, `isEnabled`, `getTokenVersion`, `getCreatedAt`, `getUpdatedAt`, `getRoles` (read-only view). No public password setter or mutable roles accessor. Do not use generated `toString`/equals/hashCode involving hash or relationships. Entity is never serialized as API output. Baseline allows many roles in schema, but public registration only assigns USER, bootstrap only ADMIN. No public role-management API; future grant/revoke methods must increment token version and acquire the same account lock.

## Repositories

```java
public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByCode(RoleCode code);
}

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByUsername(String username);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findByUsername(String username);

    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithRolesById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
```

Call lock query within write transaction; load roles while transaction open. Don't combine a collection fetch join with pageable query. List baseline: fetch page of users, map roles inside read transaction with bounded batch fetching (`hibernate.default_batch_fetch_size=32`) or second query using page IDs; avoid N+1 and duplicate pagination rows. Use DB-generated ID only; never rely on an arbitrary token-supplied username to locate an account. A duplicate username after a successful `exists` check must still be translated from the named SQL constraint into 409; `saveAndFlush` inside transaction makes immediate constraint checking practical. Do not translate unrelated constraint violations to username errors.

No delete endpoint in baseline. Status changes disable rather than remove users. A disabled account cannot use bearer or login even after previously signing a token. Re-enabling does not restore revoked tokens. Account locking for token version increments prevents lost updates during concurrent logout/status changes.
