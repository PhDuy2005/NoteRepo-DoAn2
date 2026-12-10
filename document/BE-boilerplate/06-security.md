# 06 — Authentication and authorization

[Entry point](BOILERPLATE.md) | [Quality gates](07-code-quality.md)

## Security design

Use Spring Security resource server with Nimbus JWT, not the old custom JWT parser or a custom bearer filter. This is a first-party login API issuing a local access token; it is not a full OAuth2 authorization server. Stateless bearer-only transport, no cookies and no server-side HTTP sessions. CSRF disabled only for this bearer-only API; adding cookie auth requires re-evaluation. TLS mandatory in production. Access tokens live 15 minutes (max 30); no refresh in baseline. HS256 with random base64 key >=32 bytes; keys unique per deployment, external secrets. Future distributed services should prefer asymmetric keys or external identity provider.

Claims: `iss`, `aud` (list), `sub` (immutable decimal user ID), `iat`, `exp`, `jti` (random UUID), `ver` (nonnegative integer token version). No passwords, profile data or authoritative roles in tokens. Verify signature with algorithm pinned, required claims and types, issuer and audience, expiry and future issue time. Clock skew max 30s (document and test); reject missing exp/iat/jti/ver/sub even if default validator permits missing claims. A valid token does not imply a valid account: lookup persisted user/roles on every protected request. Reject missing/disabled account or mismatched version with 401; use current DB roles mapped to `ROLE_USER` / `ROLE_ADMIN`. No role trust from headers, body or token claims. Avoid caching live authorization in baseline.

## JWT configuration and issuance (source fragments)

Bind `JwtProperties` to `app.jwt` using `@ConfigurationProperties` and validation; `String secretBase64`, `String issuer`, `String audience`, `Duration accessTokenTtl`. Validate all at startup per 01. Redact `toString` or do not generate one. Bean `Clock.systemUTC()` for deterministic tests. Build one secret key from decoded bytes using `SecretKeySpec(bytes, "HmacSHA256")`. No hardcoded key or fallback.

```java
@Bean
PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
}

@Bean
JwtEncoder jwtEncoder(SecretKey jwtKey) {
    return NimbusJwtEncoder.withSecretKey(jwtKey).algorithm(MacAlgorithm.HS256).build();
}

@Bean
JwtDecoder jwtDecoder(SecretKey jwtKey, JwtProperties properties, Clock clock) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey)
            .macAlgorithm(MacAlgorithm.HS256).build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ofSeconds(30));
    timestamps.setClock(clock);
    OAuth2TokenValidator<Jwt> claims = jwt -> validateRequiredClaims(jwt, properties, clock);
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(properties.issuer()), timestamps, claims));
    return decoder;
}
```

Complete `validateRequiredClaims` as a pure function returning `OAuth2TokenValidatorResult.success()` or `failure(new OAuth2Error("invalid_token"))`. Check `jwt.getAudience()` contains configured audience; `getSubject()` parses to positive Long with canonical decimal syntax; issuer checked by composed validator; `getIssuedAt()` and `getExpiresAt()` non-null; iat <= clock.instant()+30s; exp > iat and lifetime <= configured TTL (seconds); jti present and valid UUID; ver is integral nonnegative number representable as long (do not truncate floating-point values). Reject unexpected types and malformed input as `invalid_token`, not 500. Validate nbf when present. The default timestamp validator may have wider tolerance; the additional explicit 30s validator must also pass. Do not disable default validators to silence tests. Use Spring Security 7 APIs matching the resolved dependency version.

`JwtTokenService` constructor dependencies `JwtEncoder`, `JwtProperties`, `Clock`; method fragments:

```java
public String issue(Long userId, long version) {
    Instant now = clock.instant();
    JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(properties.issuer())
            .audience(List.of(properties.audience()))
            .subject(userId.toString())
            .issuedAt(now)
            .expiresAt(now.plus(properties.accessTokenTtl()))
            .id(UUID.randomUUID().toString())
            .claim("ver", version)
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
}

public long expiresIn() {
    return properties.accessTokenTtl().toSeconds();
}
```

## Live principal and authorization

`CurrentUser` record `(Long id, String username, long tokenVersion)`; no password hash or token in it. `LiveUserJwtConverter` is a Spring component implementing `Converter<Jwt, AbstractAuthenticationToken>`; transaction on public `convert`. Return authenticated `UsernamePasswordAuthenticationToken` with `CurrentUser` as principal, null credentials, and DB-derived authorities. It is used only after successful JWT decoder verification. `@AuthenticationPrincipal CurrentUser` then works in controllers. A custom `AbstractAuthenticationToken` with principal is also acceptable if tests verify it.

```java
@Override
@Transactional(readOnly = true)
public AbstractAuthenticationToken convert(Jwt jwt) {
    Long id = Long.valueOf(jwt.getSubject());
    long version = ((Number) jwt.getClaims().get("ver")).longValue();
    User user = userRepository.findWithRolesById(id)
            .orElseThrow(() -> new InvalidBearerTokenException("Invalid token"));
    if (!user.isEnabled() || user.getTokenVersion() != version) {
        throw new InvalidBearerTokenException("Invalid token");
    }
    List<SimpleGrantedAuthority> authorities = user.getRoles().stream()
            .map(role -> new SimpleGrantedAuthority(role.getCode().authority()))
            .toList();
    CurrentUser principal = new CurrentUser(id, user.getUsername(), version);
    return UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
}
```

Do not register the converter as a servlet filter. Verify exceptions actually map to 401 via resource-server handler. User DB unavailability is a server failure, not a grant of access or a stale authorization fallback. Disable and logout take effect on subsequent requests; cannot retroactively cancel a request already authorized and in flight. Sensitive write operations with stronger concurrency guarantees must re-check current actor in the write transaction.

## Filter chain (source fragment)

```java
@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            LiveUserJwtConverter converter,
            AuthenticationEntryPoint entryPoint,
            AccessDeniedHandler deniedHandler) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers("/api/v1/users", "/api/v1/users/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .build();
    }
}
```

Public endpoints may still reject an invalid bearer header supplied by client; document that login/register should omit it. No broad `/auth/**` or `/actuator/**` permit-all. CORS bean with configured comma-separated exact origins (empty = no cross-origin access); methods GET, POST, PATCH, PUT, DELETE, OPTIONS, headers Authorization and Content-Type, exposed X-Request-Id, credentials false. Reject wildcard and malformed origins, allow preflight through CorsFilter, test both allowed and denied origins; don't make all OPTIONS public independently of CORS. For frontend use Authorization header, prefer in-memory access token; no refresh cookie or localStorage recommendation. Cache-control no-store for auth responses and errors. In deployment configure ingress TLS, rate limits on login and registration, request/body size limits, no auth header logging, and audit administrative changes without secrets. These deployment controls must be documented, not claimed active locally.

## Initial admin provisioning

One-off `admin-bootstrap` profile / runner: application starts with `spring.main.web-application-type=none`, security web configuration conditional on servlet app, Flyway runs, read `BOOTSTRAP_ADMIN_USERNAME` and `BOOTSTRAP_ADMIN_PASSWORD` only in that profile. Reuse username/password validation and BCrypt. `AdminBootstrapService` transaction: find normalized username; if existing ADMIN account, return already provisioned without changing password/status; if existing non-admin, fail closed and never elevate. Otherwise load ADMIN role, save user with ADMIN only. Do not accept arbitrary role or print password. Run as separate process using temporary secure env injection, no credentials in command args, remove env afterwards, and document exit codes. Use same uniqueness constraint; concurrent duplicate must fail safely and be retried only after inspection. Runner closes application and exits, no open web port. Normal profile never provisions admin implicitly. Alternative: equivalent documented controlled CLI process with same validation and tests. No HTTP bootstrap endpoint.

## Optional extensions, not baseline

Refresh tokens: random opaque tokens, only hashes stored, rotation/reuse detection, revocation and replay tests; cookie transport needs CSRF protections. Permission-based RBAC: add permission codes and role-permission relation, explicit method-level checks, migrations and deny-by-default tests; no reliance on matching raw request path strings. Password reset, email verification, MFA, external IdP, account deletion and detailed security audit require separate design. Do not claim these are implemented by this baseline.

References: [Spring Security JWT resource server](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html), [NimbusJwtEncoder API](https://docs.spring.io/spring-security/site/docs/current/api/org/springframework/security/oauth2/jwt/NimbusJwtEncoder.html), [Boot 4 migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).
