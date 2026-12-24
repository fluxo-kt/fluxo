package kt.fluxo.test

/**
 * Marks a test as ignored for JS and Wasm, so what it checks is unverified there.
 *
 * Use it only for a test those platforms cannot run (it blocks their only thread or needs `runBlocking`), with that
 * reason beside the annotation. A timeout or a flaky result is a defect to fix, not a reason to skip.
 */
@OptionalExpectation
@OptIn(ExperimentalMultiplatform::class)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
expect annotation class IgnoreJs()
