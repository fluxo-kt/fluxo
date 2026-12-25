@file:Suppress("UnstableApiUsage")

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
    }

    // Dogfood the in-repo harness locally; on CI — or any fresh checkout without the sibling —
    // resolve the PUBLISHED io.github.fluxo-kt.fluxo-kmp-conf plugin, so CI builds exactly what
    // external consumers get. Computed inside pluginManagement because that block is
    // evaluated before the settings-script body — a top-level val would be out of scope here.
    // providers.*/settingsDir keep it configuration-cache-correct under strict CC.
    //
    // Baselining tasks (verification-metadata, dependency-guard) MUST capture the *published*
    // plugin graph; composite mode resolves the harness from the filesystem, skips Plugin Portal,
    // and produces baselines that miss the published JAR + transitive POMs (or the harness's own
    // classpath coord on the root `:dependencyGuard`) — which then blows up every CI job on the
    // next push (AGENTS.md gotcha #29). Making the predicate self-aware on baseline-write tasks
    // structurally eliminates the human-discipline-around-a-flag failure mode for the whole class.
    // Public StartParameter API — `writeDependencyVerifications` (plural, no "Metadata" suffix)
    // backs `--write-verification-metadata <sha256,…>` and is empty when no checksums were
    // requested.
    val isWritingVerificationMetadata =
        gradle.startParameter.writeDependencyVerifications.isNotEmpty()

    val isWritingDepGuardBaseline = gradle.startParameter.taskNames.any { taskName ->
        // Match both `:<subproject>:dependencyGuardBaseline` and bare `dependencyGuardBaseline`.
        taskName.endsWith("dependencyGuardBaseline", ignoreCase = true)
    }
    val isWritingBaseline = isWritingVerificationMetadata || isWritingDepGuardBaseline
    val useLocalHarness = !isWritingBaseline && (
        providers.gradleProperty("fluxo.dogfood").orNull?.toBooleanStrictOrNull()
            ?: (
                providers.environmentVariable("CI").orNull?.toBooleanStrictOrNull() != true &&
                    settingsDir.resolveSibling("fluxo-kmp-conf").exists()
                )
        )
    if (useLocalHarness) {
        includeBuild("../fluxo-kmp-conf/self")
        includeBuild("../fluxo-kmp-conf")
    }
}

// Kover's report tooling (coverage-report) asks for FreeMarker 2.3.32 (GHSA-27j2-h3m2-8237: <= 2.3.34). Settings plugins
// load before any project pin applies, so the catalog's `pinned-security` bundle cannot reach it, and the catalog is not
// readable here: keep this literal equal to its `freemarker` version. Delete once coverage-report asks for a patched one.
buildscript {
    repositories { gradlePluginPortal() }
    dependencies { constraints { classpath("org.freemarker:freemarker:2.3.35") } }
}

plugins {
    // https://plugins.gradle.org/plugin/com.gradle.develocity
    id("com.gradle.develocity") version "4.6.2"
    // https://github.com/Kotlin/kotlinx-kover/releases
    // Coverage of every module, aggregated at the root. It instruments only with -Pkover (one CI
    // lane), so ordinary builds pay nothing; then check runs koverVerify, and fluxo-kmp-conf adds
    // koverLog, which this plugin lacks.
    id("org.jetbrains.kotlinx.kover.aggregation") version "0.9.11"
}

kover {
    reports {
        excludedProjects.addAll(":benchmarks", ":benchmarks:jmh")
        excludedClasses.addAll("kt.fluxo.test.*", "kt.fluxo.tests.*")
        // RELEASE as fluxo-kmp-conf reads it (environment or Gradle property).
        val isRelease = (
            providers.environmentVariable("RELEASE").orNull
                ?: providers.gradleProperty("RELEASE").orNull
            ) == "true"
        if (isRelease) {
            // Release builds inline these DSL helpers, so their coverage is not detected.
            excludedClasses.addAll("kt.fluxo.core.FluxoKt*", "kt.fluxo.core.dsl.MigrationKt*")
            // Inline/InlineOnly coverage is invalid in release mode, deprecated members need none,
            // and JvmSynthetic marks migration helpers hidden from non-Kotlin callers.
            excludesAnnotatedBy.addAll("*Inline*", "*Deprecated*", "*Synthetic*")
        }
        verify {
            rule {
                groupBy = kotlinx.kover.gradle.plugin.dsl.GroupingEntityType.APPLICATION
                bound {
                    minValue = 72
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE
                }
                bound {
                    minValue = 65
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.INSTRUCTION
                }
                bound {
                    minValue = 50
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH
                }
            }
        }
    }
}

dependencyResolutionManagement {
    // -Pfluxo.kotlin=<version> builds against another Kotlin (the pre-release workflow). It overrides one version
    // of the auto-imported gradle/libs.versions.toml: creating `libs` WITHOUT from() merges with the auto-import,
    // while adding from() fails with "you can only call the 'from' method a single time".
    providers.gradleProperty("fluxo.kotlin").orNull?.let { version ->
        versionCatalogs { create("libs") { version("kotlin", version) } }
    }

    // :kotlinNodeJsSetup requires adding of project repository
    // repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    repositories {
        google()
        mavenCentral()
        // Only the benchmarks' comparison libraries live on JitPack; anything else must never be looked up there.
        maven(url = "https://jitpack.io") { mavenContent { includeGroupByRegex("""com\.github\..+""") } }
        // No snapshot repository on purpose: this build resolves only released
        // dependencies. `0.1.0-SNAPSHOT` is the version this project *publishes*
        // to the Central Portal snapshot repo, never one it consumes. (The retired
        // OSSRH snapshot repos that used to live here have 404'd since Sonatype's
        // shutdown; re-add a live repo only if a real -SNAPSHOT dependency appears.)
    }
}

rootProject.name = "fluxo"

include(":fluxo-common")
include(":fluxo-core")
include(":fluxo-data")

// The JVM-only benchmarks need fluxo-core's JVM target, which a narrowed target set may lack: a split-targets build on
// a non-generic host (CI Windows: mingw only) or a KMP_TARGETS selection. Such builds skip the module;
// benchmark.yml builds it on every OS without narrowing. The flags are read the way fluxo-kmp-conf reads them:
// split_targets is on when present as an env var or system property, or truthy as a Gradle property.
// Deliberately coarse: any narrowing skips the module, even one that keeps the JVM target (KMP_TARGETS=JVM, a split
// build on the generic host), because telling them apart would copy fluxo-kmp-conf's target table here.
val isTargetSetNarrowed = listOf("split_targets", "SPLIT_TARGETS").any {
    providers.environmentVariable(it).isPresent || providers.systemProperty(it).isPresent ||
        providers.gradleProperty(it).orNull?.lowercase() in setOf("true", "1", "on", "y", "yes")
} || listOf(providers.environmentVariable("KMP_TARGETS"), providers.systemProperty("KMP_TARGETS"), providers.gradleProperty("KMP_TARGETS"))
    .any { !it.orNull.isNullOrEmpty() }
if (!isTargetSetNarrowed) {
    include(":benchmarks:jmh")
}
