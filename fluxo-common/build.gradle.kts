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
