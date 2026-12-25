package kt.fluxo.common.annotation

/**
 * [kotlin.js.JsExport] on Kotlin/JS, and nothing on every other target.
 *
 * The standard `JsExport` also applies to Kotlin/Wasm, which can export only top-level functions and rejects
 * the classes Fluxo exports to JavaScript.
 */
@InternalFluxoApi
@OptionalExpectation
@OptIn(ExperimentalMultiplatform::class)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.FILE,
)
@Retention(AnnotationRetention.BINARY)
public expect annotation class FluxoJsExport()
