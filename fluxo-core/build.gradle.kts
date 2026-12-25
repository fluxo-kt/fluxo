plugins {
    alias(libs.plugins.kotlinx.atomicfu)
    // Applied here (not `apply false`): the harness configures but never applies the
    // publication plugin, so it must already be on this library module's classpath.
    alias(libs.plugins.vanniktech.mvn.publish)
    // Release javadoc jars (root `useDokka`). Applied in every build, not only releases, so that `./updateBaselines`
    // can run Dokka and pin its generator dependencies; a release verifies them strictly.
    alias(libs.plugins.kotlin.dokka)
}

fkcSetupMultiplatform(
    namespace = "kt.fluxo.core",
    optIns = listOf(
        "kt.fluxo.common.annotation.ExperimentalFluxoApi",
        "kt.fluxo.common.annotation.InternalFluxoApi",
    ),
    config = {
        // Maven artifactId for this module (coordinates(group, projectName, version)).
        // Without it, all modules inherit the root projectName "Fluxo" and collide on
        // a single coordinate; this pins the published `io.github.fluxo-kt:fluxo-core`.
        projectName = "fluxo-core"
        setupCoroutines = true
        setupDependencies = true
        addStdlibDependency = true
    },
    kotlin = {
        common {
            main.dependencies {
                api(projects.fluxoCommon)
                // Public types extend coroutines types (Store is a StateFlow and a CoroutineScope), so consumers need it on
                // their compile classpath; the harness's setupCoroutines adds it only as an implementation dependency.
                api(libs.kotlinx.coroutines.core)
            }
        }
    },
)

extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    // Lazy + absence-tolerant: harness target-split variants (e.g. windows split_targets)
    // exclude the android target, and `targets.named("android")` would throw at config time.
    // `matching { }.configureEach { }` is a no-op when the target isn't registered.
    targets.matching { it.name == "android" }.configureEach {
        (this as com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget)
            .withHostTest {}
    }
    sourceSets.matching { it.name == "androidHostTest" }.configureEach {
        dependsOn(sourceSets.named("commonJvmTest").get())
    }
    sourceSets.matching { it.name == "androidMain" }.configureEach {
        dependencies {
            compileOnly(libs.androidx.annotation)
        }
    }
}
