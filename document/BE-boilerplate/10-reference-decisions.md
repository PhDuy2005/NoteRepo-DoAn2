# 10 — Reference and design decisions

[Entry point](BOILERPLATE.md)

## Source inspected

Reference repository: `PhDuy2005/Java-CoBan` (formerly `DuyPTK/Java-CoBan`), branch `training/duyptk/student-management`, commit `d988fbd1125caa057c7c0759a6add0fd1fcf9052`.

- [Old boilerplate directory](https://github.com/PhDuy2005/Java-CoBan/tree/d988fbd1125caa057c7c0759a6add0fd1fcf9052/BE/BaiTap-RS/boilerplate): summary, entities, DTOs, repositories, services, controllers/utilities, configuration. The old example names a different project and uses Java 17, Boot 4.0.5, UUIDv7 and user/role/permission; it is not identical to the running project.
- [Build configuration](https://github.com/PhDuy2005/Java-CoBan/blob/d988fbd1125caa057c7c0759a6add0fd1fcf9052/BE/BaiTap-RS/build.gradle.kts): Java 21, Boot 4.0.7, Gradle Kotlin DSL, PMD 7.16.0, Checkstyle 10.26.1, JaCoCo 0.8.13; wrapper Gradle 9.5.1.
- [Source tree](https://github.com/PhDuy2005/Java-CoBan/tree/d988fbd1125caa057c7c0759a6add0fd1fcf9052/BE/BaiTap-RS/src/main/java/com/JavaTraining/BaiTap_RS): feature-first user module, user roles, DTOs, global config/security/common. Actual user entity uses Long and many-to-many roles; login/register/account/logout exist. Current logout controller returns no content without server revocation; custom JWT implementation and filter are project-specific.
- [Checkstyle](https://github.com/PhDuy2005/Java-CoBan/blob/d988fbd1125caa057c7c0759a6add0fd1fcf9052/BE/BaiTap-RS/config/checkstyle/checkstyle.xml) and [PMD](https://github.com/PhDuy2005/Java-CoBan/blob/d988fbd1125caa057c7c0759a6add0fd1fcf9052/BE/BaiTap-RS/config/pmd/ruleset.xml): actual settings inspected; old Checkstyle uses warning severity and a stale special import package; old PMD imports broad categories with exceptions.

## Deliberate defaults and departures

| Subject | New baseline | Reason |
|---|---|---|
| Packaging | feature-first, lowercase, layer names preserved | reusable across unrelated domains |
| Lombok | compile-only and annotation processing for main/test, with restricted entity usage | reduce repetitive code while keeping persistence and secret-bearing behavior explicit |
| Stack | actual Java 21 / Boot 4 / Gradle Kotlin DSL | match current project rather than stale old boilerplate |
| User identity | Long ID, normalized username, many-to-many roles | close to current implementation; simpler than UUID generator |
| Auth | standard Spring Security JWT / Nimbus, HS256 | remove handwritten signing/verification |
| Authorization | USER/ADMIN, live DB role/status/version | no education-specific roles, no stale privilege claims |
| Token | 15 min, access-only, logout revokes all sessions | bounded lifetime and explicit revocation; refresh optional |
| Provisioning | controlled one-off ADMIN bootstrap | no default credentials or role injection |
| Database | MySQL/Flyway/validate | deterministic reproducible migrations, no automatic schema update |
| API | direct success DTO, consistent error JSON | avoid response advice wrapping edge cases; deliberate breaking change from old envelope |
| Quality | both source sets, explicit starter PMD set, strict Checkstyle | clean baseline, no inherited project-specific suppression |
| Tests | real MySQL and negative JWT/RBAC matrix | prove behavior beyond mocked requests |

All departures are decisions for a **new** project, not instructions to migrate Java-CoBan in place. No repository changes have been made. No old domain business code or actual credentials are included. The Markdown snippets are implementation templates, not compiled source: validation of Gradle resolution, XML rules, schema mappings, Spring Security wiring and full tests belongs to the implementation stage. The pinned versions reflect the inspected project, not a claim that they are the latest or most secure available. See official references in 06 and 07.
