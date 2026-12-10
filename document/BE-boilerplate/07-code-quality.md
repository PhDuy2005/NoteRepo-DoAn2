# 07 — PMD, Checkstyle and code quality

[Entry point](BOILERPLATE.md) | [Tests and CI](08-tests-ci.md)

Reference Java-CoBan uses Gradle plugins `checkstyle`, `pmd`, `jacoco`, Checkstyle 10.26.1 and PMD 7.16.0. Retain these known project versions for the baseline, validate tooling on JDK 21, and update only in a deliberate compatibility change. The old Checkstyle config had warning severity and a project-specific package regexp; this baseline uses errors and no blanket exceptions. These examples are an intentionally small enforceable starting set, not the entire old PMD category ruleset.

## Gradle Kotlin DSL (append to build.gradle.kts; plugins declared in 01)

```kotlin
checkstyle {
    toolVersion = "10.26.1"
    configFile = file("$rootDir/config/checkstyle/checkstyle.xml")
    isIgnoreFailures = false
    maxErrors = 0
    maxWarnings = 0
    configProperties = mapOf("projectPackageRegExp" to "^com\\.example\\.backend(\\.|$)")
}

tasks.withType<Checkstyle>().configureEach {
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

pmd {
    toolVersion = "7.16.0"
    isIgnoreFailures = false
    isConsoleOutput = true
    ruleSetFiles = files("$rootDir/config/pmd/ruleset.xml")
    ruleSets = emptyList()
}

tasks.withType<Pmd>().configureEach {
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

jacoco { toolVersion = "0.8.13" }
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
}
tasks.check {
    dependsOn("checkstyleMain", "checkstyleTest", "pmdMain", "pmdTest", "jacocoTestReport")
}
```

Replace `projectPackageRegExp` when BASE_PACKAGE changes (escape literal dots). If Kotlin DSL cannot resolve `Checkstyle`/`Pmd`, import `org.gradle.api.plugins.quality.Checkstyle` and `org.gradle.api.plugins.quality.Pmd` at top of script. Keep no `ignoreFailures=true`, broad exclusions or `-x` in CI.

Lombok annotation processing must run for both main and test compilation. Checkstyle and PMD still inspect authored Java source; generated accessors and constructors do not excuse violations or justify disabling rules. If an annotation causes a false positive, verify it with the actual report and apply the narrow exception policy below.

## config/checkstyle/checkstyle.xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE module PUBLIC
    "-//Checkstyle//DTD Checkstyle Configuration 1.3//EN"
    "https://checkstyle.org/dtds/configuration_1_3.dtd">
<module name="Checker">
    <property name="charset" value="UTF-8"/>
    <property name="severity" value="error"/>
    <module name="NewlineAtEndOfFile"/>
    <module name="FileTabCharacter"/>
    <module name="LineLength">
        <property name="max" value="120"/>
        <property name="ignorePattern" value="^package .*|^import .*|https?://.*"/>
    </module>
    <module name="TreeWalker">
        <module name="AvoidStarImport"/>
        <module name="UnusedImports"/>
        <module name="RedundantImport"/>
        <module name="CustomImportOrder">
            <property name="customImportOrderRules"
                      value="STATIC###STANDARD_JAVA_PACKAGE###THIRD_PARTY_PACKAGE###SPECIAL_IMPORTS"/>
            <property name="standardPackageRegExp" value="^(java|javax)\."/>
            <property name="thirdPartyPackageRegExp" value=".*"/>
            <property name="specialImportsRegExp" value="${projectPackageRegExp}"/>
            <property name="separateLineBetweenGroups" value="true"/>
            <property name="sortImportsInGroupAlphabetically" value="true"/>
        </module>
        <module name="PackageName">
            <property name="format" value="^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)*$"/>
        </module>
        <module name="TypeName"/>
        <module name="MethodName"/>
        <module name="MemberName"/>
        <module name="ParameterName"/>
        <module name="LocalVariableName"/>
        <module name="ConstantName"/>
        <module name="OuterTypeFilename"/>
        <module name="OneTopLevelClass"/>
        <module name="ModifierOrder"/>
        <module name="NeedBraces"/>
        <module name="LeftCurly"/>
        <module name="RightCurly"/>
        <module name="WhitespaceAfter"/>
        <module name="WhitespaceAround">
            <property name="allowEmptyConstructors" value="true"/>
            <property name="allowEmptyMethods" value="true"/>
            <property name="allowEmptyTypes" value="true"/>
        </module>
        <module name="OneStatementPerLine"/>
        <module name="EqualsHashCode"/>
        <module name="StringLiteralEquality"/>
        <module name="MissingOverride"/>
        <module name="AnnotationLocation"/>
        <module name="SuppressionCommentFilter"/>
    </module>
</module>
```

Check import-order rule precedence with a generated source file (standard/javax, external org/com/jakarta, internal BASE_PACKAGE); if overlapping patterns classify project imports incorrectly, narrow third-party regexp to `^(?!<escaped base package>(\.|$)).+` and preserve the same intended groups. Use the actual Checkstyle report to confirm. Do not disable package naming or import checks. Configure IDE format/import settings to match these rules.

## config/pmd/ruleset.xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<ruleset name="Backend baseline"
    xmlns="http://pmd.sourceforge.net/ruleset/2.0.0"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://pmd.sourceforge.net/ruleset/2.0.0 https://pmd.github.io/schema/ruleset_2_0_0.xsd">
    <description>Small explicit set of high-value rules for Java backend and tests.</description>
    <rule ref="category/java/bestpractices.xml/UnusedPrivateField"/>
    <rule ref="category/java/bestpractices.xml/UnusedPrivateMethod"/>
    <rule ref="category/java/bestpractices.xml/UnusedLocalVariable"/>
    <rule ref="category/java/bestpractices.xml/UnusedAssignment"/>
    <rule ref="category/java/bestpractices.xml/UseCollectionIsEmpty"/>
    <rule ref="category/java/errorprone.xml/EmptyCatchBlock"/>
    <rule ref="category/java/errorprone.xml/BrokenNullCheck"/>
    <rule ref="category/java/errorprone.xml/CompareObjectsWithEquals"/>
    <rule ref="category/java/errorprone.xml/ReturnEmptyCollectionRatherThanNull"/>
    <rule ref="category/java/errorprone.xml/CloseResource"/>
    <rule ref="category/java/errorprone.xml/AvoidDuplicateLiterals">
        <properties>
            <property name="maxDuplicateLiterals" value="5"/>
        </properties>
    </rule>
    <rule ref="category/java/design.xml/CyclomaticComplexity"/>
    <rule ref="category/java/design.xml/NPathComplexity"/>
    <rule ref="category/java/performance.xml/BigIntegerInstantiation"/>
</ruleset>
```

PMD 7 rules can move or have properties renamed; verify every ref against the pinned PMD release docs and run `pmdMain pmdTest` before accepting. If a rule is unavailable, replace with its documented equivalent and record it; never silently delete checks. Framework-generated false positives (e.g. JPA reflective callbacks) require minimal `@SuppressWarnings("PMD.RuleName")` with comment naming the framework reason and scope. No class-wide blanket suppression unless unavoidable and reviewed. Checkstyle comment suppression only for one named check using matching `CHECKSTYLE:OFF: <check>` / `CHECKSTYLE:ON: <check>` if explicitly configured with check-specific regex; otherwise do not use suppression comments. Prefer rule fixes. Avoid `NOPMD` (suppresses multiple rules). Review each exception in final report.

## Commands and reports

```sh
./gradlew checkstyleMain checkstyleTest
./gradlew pmdMain pmdTest
./gradlew test jacocoTestReport
./gradlew clean check
```

Windows: replace `./gradlew` with `gradlew.bat`. Reports: `build/reports/checkstyle/`, `build/reports/pmd/`, `build/reports/tests/test/`, `build/reports/jacoco/test/`. Checkstyle enforces structure, formatting and naming; PMD detects problematic patterns and complexity; neither substitutes for integration/security tests. JaCoCo reports coverage (no arbitrary percentage threshold in v1); critical security branches must have concrete negative tests. CI uploads reports even on failure, and blocks merge if `check` fails. Do a negative smoke test in a temporary uncommitted Java file: intentionally add a wildcard import or tab, confirm Checkstyle fails; add an unused private field or empty catch, confirm PMD fails; remove probe and rerun clean check. No probes remain in committed code.

References: [Gradle Checkstyle](https://docs.gradle.org/current/userguide/checkstyle_plugin.html), [Gradle PMD](https://docs.gradle.org/current/userguide/pmd_plugin.html), [PMD rules](https://docs.pmd-code.org/pmd-doc-7.16.0/pmd_rules_java.html), [Checkstyle checks](https://checkstyle.org/checks.html).
