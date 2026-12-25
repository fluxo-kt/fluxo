@file:Suppress("SpreadOperator")

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest
import org.jetbrains.kotlin.gradle.targets.js.testing.mocha.KotlinMocha
import java.net.URI

// Security pins (catalog bundle `pinned-security`) for the classes the build actually runs. The harness pins the
// same bundle with `eachDependency`, but it registers them inside its own apply(), after `plugins {}`
// has resolved and loaded the plugin classpath, so they only change later re-resolutions such as
// `buildEnvironment` and the dependency-guard snapshot: those reports show the pins while the root script's
// classloader still loads the unpinned jars. `buildscript {}` runs before `plugins {}`, so these constraints
// reach the real classpath. Constraints only raise versions.
buildscript {
    dependencies {
        constraints {
            libs.bundles.pinned.security.get().forEach { add("classpath", "${it.module}:${it.version}") }
        }
    }
}

plugins {
    alias(libs.plugins.android.lib) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.dokka) apply false
    alias(libs.plugins.fluxo.bcv.js) apply false
    // `apply false`, but declared here so the publication plugin loads into the root
    // plugin classloader the harness shares — the harness is compiled `compileOnly`
    // against vanniktech and configures MavenPublishBaseExtension reflectively, so the
    // classes must be visible to it. Library modules then apply it from this classpath.
    alias(libs.plugins.vanniktech.mvn.publish) apply false
    alias(libs.plugins.fluxo.kmp.conf)
}

val isRelease by isRelease()

// JitPack (jitpack.yml) builds a commit on request; fluxo-kmp-conf publishes such a build under the coordinates
// JitPack serves (JITPACK/GROUP/ARTIFACT/VERSION), so only the Dokka switch below reads the flag.
val jitpack = providers.environmentVariable("JITPACK").orNull == "true"

// The release workflow sets SCM_TAG; snapshots publish from main. `publicationConfig` has its own `scmTag`, but it is
// still null while the block runs.
val licenseRef = providers.environmentVariable("SCM_TAG").orElse("main")

// Setup project defaults.
fkcSetupRaw {
    explicitApi()

    // Default KMP setup.
    defaults {
        // The target groups add only what the running Kotlin fully supports, so they skip the Intel targets
        // Kotlin 2.4.20 deprecates and never add iosX64. Fluxo keeps publishing those four until Kotlin removes them:
        // dropping a target takes its artefacts away from consumers, so it waits for the Kotlin version that forces it.
        allDefaultTargets()
        iosX64()
        // Kotlin 2.5 (the pre-release build) removes these three, and an explicit call to a removed target fails the
        // build; iosX64 is still accepted there (2.5.0-Beta1).
        if (!providers.gradleProperty("fluxo.kotlin").isPresent) {
            macosX64()
            tvosX64()
            watchosX64()
        }
        // Not in the default groups: publishes fluxo for WASI runtimes, which need no JS environment.
        @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
        wasmWasi()
    }

    projectName = "Fluxo"
    description = "Kotlin Multiplatform MVI / MVVM+ framework"
    githubProject = "fluxo-kt/fluxo"
    group = "io.github.fluxo-kt"

    // Publish all library modules to Maven Central (Central Portal) via vanniktech.
    // POM name/URL/SCM derive from projectName/githubProject/group above. The harness defaults the license to
    // Apache-2.0, so it is set here to match LICENSE.
    enablePublication = true
    publicationConfig {
        developerId = "amal"
        developerName = "Art Shendrik"
        developerEmail = "artyom.shendrik@gmail.com"
        licenseName = "MIT + No Capture License (MITNC-1.1)"
        // The release tag, not a branch: a published version keeps the license it was released with.
        licenseUrl = "https://github.com/fluxo-kt/fluxo/blob/${licenseRef.get()}/LICENSE"
    }
    // Release javadoc jars carry Dokka HTML API docs. The harness wires Dokka into the javadoc jar only for
    // non-SNAPSHOT versions (the output is large); snapshots publish an empty javadoc jar, which Central accepts.
    // Not on JitPack: its commit version counts as a release, and the source links would name a nonexistent tag.
    useDokka = !jitpack

    setupVerification = true
    enableSpotless = true
    enableApiValidation = true
    apiValidation {
        tsApiChecks = true
        klibValidationEnabled = true
    }

    allWarningsAsErrors = true
    // Compile and test on the JDK of the bytecode target (javaLangTarget), not on the Gradle daemon's JDK:
    // the daemon runs a newer JDK (gradle/gradle-daemon-jvm.properties), and without a toolchain kotlinc
    // would compile against its class library and JVM tests would run on it instead of the consumer floor.
    setupJvmToolchain = true
    // No worker-thread copy of the native tests (`<target>BackgroundTest`, -trw): they catch code bound to the main
    // thread or to thread-local state, and fluxo's sources use neither (no @ThreadLocal, main dispatcher or
    // main-thread API), so they would only add native link and test time (+42% on a full local native test run).
    // Turn this on when fluxo gains such code, e.g. a Dispatchers.Main or Apple main-queue integration.
    backgroundNativeTests = false
    useIndyLambdas = isRelease
    optInInternal = true
    optIns = listOf(
        "kotlin.js.ExperimentalJsExport",
    )

    // TODO: BinaryCompatibilityValidatorConfig.disableForNonRelease = true
}


// Drift gate: rejects deprecated/removed/no-op Gradle-properties keys with rationale.
// Parsing via java.util.Properties — regex would mishandle line continuations + escapes
// that real .properties files honour. `@CacheableTask` because the inputs are
// declarative; PathSensitivity.NONE because we read by file content, not path.
@CacheableTask
abstract class CheckForbiddenFlagsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val propertiesFile: RegularFileProperty

    @get:Input
    abstract val forbidden: MapProperty<String, String>

    // Keys whose value is a prefix-match — handles families like
    // `android.defaults.buildfeatures.*` (AGP 9, AGENTS.md gotcha #21) without
    // enumerating each leaf.
    @get:Input
    abstract val forbiddenPrefixes: MapProperty<String, String>

    @TaskAction
    fun verify() {
        // ISO-8859-1 is the canonical .properties encoding per java.util.Properties spec.
        val props = java.util.Properties()
        propertiesFile.get().asFile.bufferedReader(Charsets.ISO_8859_1).use { props.load(it) }
        val violations = mutableListOf<Pair<String, String>>()
        val present: Set<String> = props.stringPropertyNames()
        for ((key, rationale) in forbidden.get()) {
            if (key in present) violations += key to rationale
        }
        for ((prefix, rationale) in forbiddenPrefixes.get()) {
            for (key in present) {
                if (key.startsWith(prefix)) violations += key to rationale
            }
        }
        if (violations.isNotEmpty()) {
            val msg = buildString {
                appendLine("Forbidden Gradle properties detected in ${propertiesFile.get().asFile}:")
                appendLine()
                for ((key, rationale) in violations) {
                    appendLine("  - `$key` = `${props[key]}`")
                    appendLine("    $rationale")
                }
                appendLine()
                appendLine("Remove these keys. The rationale per key documents why each is no-op,")
                appendLine("deprecated, removed upstream, or actively harmful at the current toolchain.")
            }
            throw GradleException(msg)
        }
    }
}

val checkForbiddenFlags = tasks.register<CheckForbiddenFlagsTask>("checkForbiddenFlags") {
    description = "Rejects deprecated/removed/no-op Gradle-properties keys; drift gate."
    group = "verification"
    propertiesFile.set(layout.projectDirectory.file("gradle.properties"))
    forbidden.putAll(
        mapOf(
            "kotlin.native.binary.memoryModel" to
                "Deprecated since Kotlin 1.7.20; the new MM is the only one supported in K2.x. Setting this key is a no-op that misleads readers.",
            "kotlin.mpp.androidSourceSetLayoutVersion" to
                "Only layout v2 supported in K2.x; the property is silently ignored.",
            "kotlin.compiler.preciseCompilationResultsBackup" to
                "Always-on in K2.x; the property is silently ignored.",
            "kotlin.incremental.useClasspathSnapshot" to
                "Always-on in K2.x; the property is silently ignored.",
            "kotlin.mpp.import.enableKgpDependencyResolution" to
                "Removed in K2.x; KGP's own dependency resolution is now the only path.",
            "kotlin.mpp.stability.nowarn" to
                "KMP went stable in Kotlin 1.9; the suppression flag is obsolete.",
            "org.gradle.unsafe.watch-fs" to
                "Replaced by stable `org.gradle.vfs.watch` since Gradle 7.x; the unsafe variant is removed in Gradle 9.",
            "org.gradle.configureondemand" to
                "Deprecated in Gradle 9; incompatible with the current configuration-cache invariants.",
            "android.useAndroidX" to
                "Default-on since AGP 7.x; setting it is a no-op and clutters the file.",
            "android.enableJetifier" to
                "Default-off since AGP 7.x; enabling it harms build time for ~zero benefit on a clean AndroidX codebase.",
        ),
    )
    // AGP 9 rejects global build-feature defaults — configure per-module DSL instead
    // (AGENTS.md gotcha #21). Also rejects experimental Android lint/resource flags.
    forbiddenPrefixes.putAll(
        mapOf(
            "android.defaults.buildfeatures." to
                "AGP 9 rejects global build-feature defaults; configure per-module via the `android { buildFeatures { … } }` DSL.",
            "android.experimental." to
                "Lint/resource experimental flags are not honoured under AGP 9; configure per-module DSL or drop.",
        ),
    )
}

tasks.named("check") {
    dependsOn(checkForbiddenFlags)
}

// The root `classpath` baseline pins the PUBLISHED harness: settings.gradle.kts turns composite mode off for
// `dependencyGuardBaseline` (AGENTS.md gotcha #29). A dogfood build puts the sibling harness on that classpath as a
// project (`:`) with its own stdlib, so the root guard there can only report that swap and fails every local `check`.
// It still runs wherever the published harness resolves (CI, `-Pfluxo.dogfood=false`); module guards run in both modes.
// Read from the included builds, not a copy of the settings predicate, so the two can never disagree.
val localHarnessDir = rootDir.resolveSibling("fluxo-kmp-conf")
if (gradle.includedBuilds.any { it.projectDir == localHarnessDir }) {
    tasks.named { it == "dependencyGuard" }.configureEach {
        onlyIf("the root classpath baseline pins the published fluxo-kmp-conf, and this build uses the local sibling") {
            false
        }
    }
}

// Read here, not inside allprojects {}: the catalog accessor is a root-script member.
val kotlinStdlibJs = libs.kotlin.stdlib.js.get().let { "${it.module}:${it.version}" }

// Every copy must carry the license texts, and consumers get only the published files (each target has a sources jar).
// Only these two names: Android packaging drops their duplicates by default and fails on any other.
val licenseFiles = layout.projectDirectory.files("LICENSE", "NOTICE")

allprojects {
    // The supertype: Kotlin registers sources jars as `org.gradle.jvm.tasks.Jar`, not as the script-default `Jar`.
    tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach { metaInf { from(licenseFiles) } }
    tasks.withType<Zip>().named { it.startsWith("bundle") && it.endsWith("Aar") }.configureEach {
        from(licenseFiles) { into("META-INF") }
    }

    // `dependencyGuard` declares its whole project directory as output, and Spotless reads that directory, nested modules
    // included. With no order between them Gradle fails Spotless ("uses this output of task") whenever one build runs
    // both, as `check` does. The Swift package tasks that Kotlin adds on macOS overlap the same way, but there the failure
    // reads "Current thread does not hold the state lock", because Gradle evaluates their `onlyIf` from the wrong project.
    val tasksWritingWhereSpotlessReads = allprojects.map { p ->
        p.tasks.named { it.startsWith("dependencyGuard") || "UmbrellaPackageIdentifier" in it }
    }
    tasks.named { it.startsWith("spotless") }.configureEach { mustRunAfter(tasksWritingWhereSpotlessReads) }

    // The harness gives Node tests 10 s, and a healthy test ran past that on an overloaded machine. This limit must stay
    // above the tests' own one (`DEFAULT_TEST_TIMEOUT_MS`), which reports a hung test with its cause.
    tasks.withType<KotlinJsTest>().configureEach {
        doFirst { ((this as KotlinJsTest).testFramework as? KotlinMocha)?.timeout = "90s" }
    }

    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.name == "kotlin-dom-api-compat") {
                // Exclude unused DOM API.
                useTarget(kotlinStdlibJs)
            }
        }
    }

    // FIXME: Setup automatically.
    plugins.withType<org.jetbrains.dokka.gradle.DokkaPlugin> {
        extensions.configure<org.jetbrains.dokka.gradle.DokkaExtension> {
            dokkaSourceSets {
                configureEach {
                    if (name.startsWith("ios")) {
                        displayName.set("ios")
                    }

                    sourceLink {
                        localDirectory.set(rootDir)
                        // Releases link to their vX.Y.Z tag (RELEASING.md), snapshots to main, the branch they publish from.
                        // Lazy: the harness assigns the project version during configuration. Dokka runs only for
                        // release versions (useDokka above), so the snapshot branch is a fallback, not a live path.
                        remoteUrl.set(
                            provider {
                                val projectVersion = version.toString()
                                val ref = if (projectVersion.endsWith("-SNAPSHOT")) "main" else "v$projectVersion"
                                URI("https://github.com/fluxo-kt/fluxo/blob/$ref")
                            },
                        )
                        remoteLineSuffix.set("#L")
                    }
                }
            }
        }
    }
}

// Yarn resolutions for vulnerable transitive npm packages of KGP's JS test tooling (mocha, webpack). Each is
// the newest release in the major line the lock already uses, at or above every advisory's first patched
// version; delete an entry once KGP's bundled tooling pulls a patched version by itself. Advisories
// (GitHub, read 2026-12-24): brace-expansion 2.x < 2.1.7, js-yaml 4.x < 4.3.2, diff 6–8 < 8.0.3,
// serialize-javascript < 7.1.3, ws 8.x < 8.23.0 (engine.io and socket.io-adapter ask for ~8.21.0). diff and serialize-javascript cross a major from what mocha requests, and
// brace-expansion from what Karma's minimatch requests (1.x); Node and browser JS tests pass with them. mocha itself stays at KGP's bundled version: mocha 12 breaks KGP's test reporter (zero tests
// run). On a resolution-only change KGP considers build/js/package.json up to date and leaves it stale, so
// `./updateBaselines` deletes build/js and reruns every npm task before upgrading the lock (deleting alone was
// not enough once: the producers still reported UP-TO-DATE).
// The "upgrade" tasks keep every version already in the lock. To take patched releases that the requested ranges
// already allow, delete .kotlin-js-store/yarn.lock before `./updateBaselines`: the lock is then resolved afresh.
// No resolution can fix braces <= 3.0.3 (GHSA-vfj7-8cjw-p6xm, DoS on deeply nested patterns), reached only via
// KGP's Karma fork and its file watcher: no patched version exists (read 2026-10-07), so Dependabot alert #248
// is dismissed as tolerable risk (test-only; the patterns are this build's own). Once the advisory lists a
// patched version, add a resolution here, reopen the alert and delete the ignore in .kotlin-js-store/osv-scanner.toml.
// glob 10 and minimatch 9 (GHSA-3g3m-2fjr-6pw4, GHSA-c859-jr93-m5j4, GHSA-g3hv-75wg-m249) are patched only from
// glob 13 and minimatch 11, majors that mocha 11 and karma-webpack do not accept; they match only this build's own
// test-file patterns. A resolution for them must be limited to those two requesters, because Karma needs minimatch 3.
plugins.withType<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin> {
    the<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension>().apply {
        resolution("brace-expansion", "2.1.8")
        resolution("js-yaml", "4.3.3")
        resolution("diff", "8.0.4")
        resolution("serialize-javascript", "7.1.6")
        resolution("ws", "8.23.4")
    }
}
