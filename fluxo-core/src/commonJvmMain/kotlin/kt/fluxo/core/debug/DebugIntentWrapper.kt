@file:Suppress(
    "INVISIBLE_MEMBER",
    "INVISIBLE_REFERENCE",
    "KotlinRedundantDiagnosticSuppress",
    "NOTHING_TO_INLINE",
)

package kt.fluxo.core.debug

import kt.fluxo.core.FluxoIntent
import kt.fluxo.core.dsl.StoreScope
import java.lang.reflect.AccessibleObject
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.Continuation
import kotlin.internal.InlineOnly
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.FunctionBase
import kotlin.jvm.internal.Ref

// TODO: Only for test/debug variants?
@Suppress("UNCHECKED_CAST", "ReturnCount")
internal actual fun <I> debugIntentWrapper(intent: I): I {
    if (!DEBUG || intent is FluxoIntentDebug<*, *>) return intent
    val fluxoIntent = (intent as? FluxoIntent<Any?, Any>) ?: return intent

    @Suppress("ThrowingExceptionsWithoutMessageOrCause")
    val traceElement = Throwable().stackTrace.getOrNull(2)
    var methodName = traceElement?.methodName.let {
        when {
            !it.isNullOrEmpty() && it != "invoke" && it != "invokeSuspend" -> it

            // function name
            else -> traceElement?.className?.substringAfterLast('.') // class name
        }
    }

    if (methodName != null && '$' in methodName) {
        methodName = methodName.split('$').lastOrNull { it.any { c -> !c.isDigit() } }
    }

    // Kotlin stores values captured by lambda in `$<name>` fields, let's get values
    val clazz = fluxoIntent.javaClass
    val arguments: List<Pair<String, Any?>> = intentArgumentsCache[clazz]
        ?.map { (name, field) -> name to field[fluxoIntent] }
        ?: reflectArgs(clazz, fluxoIntent)

    return FluxoIntentDebug(methodName, arguments, fluxoIntent) as I
}

private fun reflectArgs(clazz: Class<FluxoIntent<Any?, Any>>, fluxoIntent: FluxoIntent<Any?, Any>): List<Pair<String, Any?>> {
    val args = ArrayList<Pair<String, Any?>>()
    val cache = ArrayList<Pair<String, Field>>()

    // Expected that fluxoIntent object will always have some fields
    fields@ for (field in clazz.declaredFields) {
        val fieldName = field.name
        val modifiers = field.modifiers
        if (modifiers and Modifier.STATIC != Modifier.STATIC) {
            @Suppress("MagicNumber")
            val startIndex = when {
                // For kotlin class lambdas (`-Xlambdas=class`/`-Xsam-conversions=class` Kotlin options)
                // funName(argName=value, argName=value, argName=value)
                fieldName.startsWith('$') -> 1

                /*
                 * For lambdas generated with `invokedynamic` (`-Xlambdas=indy`/`-Xsam-conversions=indy` Kotlin options)
                 * funName(1=value, 2=value, 3=value)
                 * See: https://kotlinlang.org/docs/whatsnew15.html#lambdas-via-invokedynamic
                 */
                fieldName.startsWith("arg$") -> 4

                else -> continue@fields
            }
            field.setAccessibleSafe()
            val name = fieldName.substring(startIndex)
            cache.add(name to field)
            args.add(name to field[fluxoIntent])
        }
    }

    if (cache.isEmpty()) {
        intentArgumentsCache[clazz] = emptyArgumentsCache
        return emptyList()
    }

    intentArgumentsCache[clazz] = cache.toTypedArray()
    args.trimToSize()
    return args
}

private fun AccessibleObject.setAccessibleSafe() {
    try {
        // TODO: No AccessibleObject.canAccess method on Android, but should we use it for Java 9+?
        @Suppress("DEPRECATION")
        if (isAccessible) {
            return
        }
        isAccessible = true
    } catch (_: RuntimeException) {
        // setAccessible not allowed by security policy
        // InaccessibleObjectException: Unable to make .. accessible (JDK9+)
    }
}

private data class FluxoIntentDebug<S, SE : Any>(
    val methodName: String?,
    val arguments: List<Pair<String, Any?>>,
    val fluxoIntent: FluxoIntent<S, SE>,
) : Function2<StoreScope<Nothing, S, SE>, Continuation<Unit>, Any?> {
    override fun invoke(scope: StoreScope<Nothing, S, SE>, continuation: Continuation<Unit>): Any? {
        @Suppress("UNCHECKED_CAST")
        val intent = fluxoIntent as Function2<StoreScope<Nothing, S, SE>, Continuation<Unit>, Any?>
        return intent(scope, continuation)
    }

    override fun toString(): String {
        val sb = StringBuilder()
        sb.append(if (methodName.isNullOrEmpty()) "<unknown>" else methodName)
        if (arguments.isNotEmpty()) {
            // A captured value can itself be a lambda or function reference.
            arguments.joinTo(sb, separator = ", ", prefix = "(", postfix = ")") { (n, v) -> "$n=${debugIntentLabel(v)}" }
        }
        return sb.toString()
    }
}

private val intentArgumentsCache = ConcurrentHashMap<Class<*>, Array<Pair<String, Field>>>()
private val emptyArgumentsCache = emptyArray<Pair<String, Field>>()


@InlineOnly
internal actual inline fun Any.debugClassName(): String? = javaClass.name

// FunctionBase marks compiler-generated lambdas, suspend lambdas and function references, and CallableReference
// also covers property references; their toString() goes through reflection. A lambda captured in a `var` sits in
// a Ref.ObjectRef, whose toString() is its element's. Indy lambdas implement neither and keep their cheap toString();
// so does FluxoIntentDebug, whose toString() labels its captured values with this function.
internal actual fun debugIntentLabel(intent: Any?): String = when (intent) {
    is FunctionBase<*>, is CallableReference -> intent.javaClass.name
    is Ref.ObjectRef<*> -> debugIntentLabel(intent.element)
    else -> intent.toString()
}
