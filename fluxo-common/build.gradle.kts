plugins {
    // Publication plugin: the harness configures but requires it applied here.
    alias(libs.plugins.vanniktech.mvn.publish)
    // Release javadoc jars (root `useDokka`). Applied in every build, not only releases, so that `./updateBaselines`
    // can run Dokka and pin its generator dependencies; a release verifies them strictly.
    alias(libs.plugins.kotlin.dokka)
}

fkcSetupMultiplatform(
    namespace = "kt.fluxo.common",
    config = {
        // Maven artifactId — without it modules collide on the root projectName.
        projectName = "fluxo-common"
        setupCoroutines = false
    },
    kotlin = {
        common.main.dependencies {
            implementation(libs.kotlin.stdlib)
        }
        jsSet.main.dependencies {
            implementation(libs.kotlin.stdlib.js)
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
}
