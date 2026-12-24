package kt.fluxo.core

import kt.fluxo.common.annotation.FluxoJsExport
import kotlin.coroutines.cancellation.CancellationException

@FluxoJsExport
public sealed interface FluxoException

/**
 * Thrown when using a closed [Store].
 */
@FluxoJsExport
public class FluxoClosedException
internal constructor(message: String, override val cause: Throwable?) :
    CancellationException(message),
    FluxoException

@FluxoJsExport
public open class FluxoRuntimeException
internal constructor(message: String?, cause: Throwable?) :
    RuntimeException(message, cause),
    FluxoException
