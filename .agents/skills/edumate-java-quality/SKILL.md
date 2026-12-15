---
name: edumate-java-quality
description: Format EduMate backend Java changes on Windows and resolve or report Gradle Checkstyle and PMD findings using the repository configuration.
---

# EduMate Java quality

Inspect the requested files and working-tree changes before choosing checks or edits. The backend root is `BE/EduMate/EduMate` relative to the repository. Read its [Gradle build](../../../BE/EduMate/EduMate/build.gradle.kts), [.editorconfig](../../../BE/EduMate/EduMate/.editorconfig), [Checkstyle configuration](../../../BE/EduMate/EduMate/config/checkstyle/checkstyle.xml) and [PMD rules](../../../BE/EduMate/EduMate/config/pmd/ruleset.xml). Preserve unrelated changes and the task's authorization boundaries.

Use the project's formatter if configured. Before executing a local Google Java Format JAR, verify its SHA-256 against a trusted independently obtained pinned value; do not download or run an unverified artifact. On Windows pass explicit paths as separate arguments using PowerShell arrays, and review the diff. Inspect the current Checkstyle import rules and adjust imports deliberately within the import section. Never apply arbitrary text replacement across Java class bodies. The current configuration separates static, standard Java, third-party and project imports; checked-in configuration remains authoritative.

A formatter's default import order can differ from this repository. Treat formatting and the project's Checkstyle result as separate checks. After any import edit, confirm imports appear only between the package declaration and the first type declaration, inspect the diff, and compile before attributing subsequent errors to the application. Do not weaken lint rules to turn an unverified rewrite green.

For a verified formatter JAR and an explicitly scoped file list, PowerShell can invoke it without building a shell command string:

```powershell
$qualityFiles = @('src/main/java/path/ChangedClass.java') # Replace with the approved files.
& java -jar $verifiedFormatterJar --replace @qualityFiles
```

From `BE/EduMate/EduMate`, select relevant Gradle wrapper tasks, for example `./gradlew.bat compileJava compileTestJava checkstyleMain checkstyleTest pmdMain pmdTest` in PowerShell, subject to task scope and dependencies. Inspect reports and exit codes. Resolve style findings within scope; investigate PMD findings and preserve business behavior and domain invariants. Do not automatically refactor business logic to silence PMD. Persistence queries belong on repository interfaces, not services.

When a running application locks a JAR, inspect the owning process before acting. Do not stop it merely to make `clean` pass. If an isolated build directory is appropriate, document the temporary Gradle init script, actual output/report paths and original failure. Compile/lint tasks are distinct from DB tests; use the existing [QA handoff](../edumate-qa-handoff/SKILL.md) when the task requires runtime verification or fixture cleanup.

Report exact commands, PASS/FAIL/NOT RUN, relevant report paths, remaining findings and blocked checks. Do not claim tests or runtime behavior were verified by static checks.
