@file:Suppress(
    "InjectDispatcher",
    "INVISIBLE_MEMBER",
    "INVISIBLE_REFERENCE",
    "KotlinRedundantDiagnosticSuppress",
    "NOTHING_TO_INLINE",
    "NO_EXPLICIT_RETURN_TYPE_IN_API_MODE",
)

package kt.fluxo.core.dsl

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kt.fluxo.core.Container
import kt.fluxo.core.FluxoIntent
import kt.fluxo.core.FluxoSettings
import kt.fluxo.core.Store
import kotlin.coroutines.ContinuationInterceptor
import kotlin.internal.InlineOnly

@InlineOnly
@Deprecated(message = "Please use container instead", replaceWith = ReplaceWith("container"))
public inline val <S, SE : Any> ContainerHost<S, SE>.store: Container<S, SE> get() = container


@InlineOnly
@Deprecated(message = "Please use emit instead", replaceWith = ReplaceWith("emit(intent)"))
public suspend inline fun <S, SE : Any> Container<S, SE>.orbit(noinline intent: FluxoIntent<S, SE>): Unit = emit(intent)

@InlineOnly
@Deprecated(message = "Please use send instead", replaceWith = ReplaceWith("send(intent)"))
public inline fun <I> Store<I, *>.accept(intent: I): Job = send(intent)


@InlineOnly
@Deprecated(message = "Please use coroutineContext instead", replaceWith = ReplaceWith("coroutineContext"))
public inline var FluxoSettings<*, *, *>.intentDispatcher: CoroutineDispatcher
    get() {
        return coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher
            ?: scope?.run { coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher }
            ?: Dispatchers.Default
    }
    set(value) {
        coroutineContext = value
    }
