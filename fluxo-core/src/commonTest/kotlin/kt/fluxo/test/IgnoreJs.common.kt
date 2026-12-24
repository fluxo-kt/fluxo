package kt.fluxo.test

/**
 * Marks test or suite as ignored for JS and Wasm, so what it checks is unverified there.
 *
 * Apart from tests that block the only thread, no cause is established: the "Timeout of 2000ms exceeded" notes beside
 * the uses cite a timeout that no longer exists and expired CI logs. Reproduce before trusting such a note.
 */
@OptionalExpectation
@OptIn(ExperimentalMultiplatform::class)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
expect annotation class IgnoreJs()
