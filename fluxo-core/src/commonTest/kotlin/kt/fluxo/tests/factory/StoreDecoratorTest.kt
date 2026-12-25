package kt.fluxo.tests.factory

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.yield
import kt.fluxo.core.Bootstrapper
import kt.fluxo.core.FluxoIntent
import kt.fluxo.core.FluxoSettings
import kt.fluxo.core.factory.FluxoStoreFactory
import kt.fluxo.core.factory.StoreDecorator
import kt.fluxo.core.factory.StoreDecoratorBase
import kt.fluxo.core.internal.FluxoIntentHandler
import kt.fluxo.test.runUnitTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertIsNot
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreDecoratorTest {
    @Test
    @Suppress("LongMethod")
    fun interface_check() = runUnitTest {
        var bootstrapped = false
        var bootstrapIntercepted = false
        var stateChanged: Int? = null
        var intentSeen = false
        var sideEffectSeen = false
        var started = false

        val handler = FluxoIntentHandler<Int, Int>()
        val settings = FluxoSettings<FluxoIntent<Int, Int>, Int, Int>().apply {
            debugChecks = false
            scope = backgroundScope
            lazy = true
            onStart {
                bootstrapped = true
            }
        }
        val store = FluxoStoreFactory.createForDecoration(initialState = 0, handler = handler, settings = settings)
        assertIs<StoreDecorator<*, *, *>>(store)
        assertIsNot<StoreDecoratorBase<*, *, *>>(store)

        val decorator = object : StoreDecoratorBase<FluxoIntent<Int, Int>, Int, Int>(store) {
            override suspend fun onBootstrap(bootstrapper: Bootstrapper<FluxoIntent<Int, Int>, Int, Int>) {
                bootstrapIntercepted = true
                // no super call!
                // super.onBootstrap(bootstrapper)
            }

            override suspend fun onStart(bootstrapper: Bootstrapper<FluxoIntent<Int, Int>, Int, Int>?) {
                super.onStart(bootstrapper)
                started = true
            }

            override fun onStateChanged(state: Int, fromState: Int) {
                super.onStateChanged(state, fromState)
                stateChanged = state
            }

            override suspend fun onIntent(intent: FluxoIntent<Int, Int>) {
                super.onIntent(intent)
                intentSeen = true
            }

            override suspend fun postSideEffect(sideEffect: Int) {
                super.postSideEffect(sideEffect)
                sideEffectSeen = true
            }
        }
        decorator.init(decorator, settings)

        decorator.start().join()
        assertFalse(bootstrapped, "bootstrapped")
        assertTrue(bootstrapIntercepted, "bootstrapIntercepted")
        assertTrue(started, "started")

        assertTrue(decorator.name.startsWith("store#"), decorator.name)
        assertTrue(decorator.toString().startsWith("Fluxo[store#"), decorator.toString())
        assertTrue(decorator.toString().endsWith("]: 0"), decorator.toString())
        assertEquals(0, decorator.value)
        assertEquals(0, decorator.first())
        assertNull(stateChanged, "stateChanged")

        decorator.value = 1
        assertEquals(1, decorator.value)
        assertEquals(1, stateChanged, "stateChanged")
        assertTrue(decorator.toString().endsWith("]: 1"), decorator.toString())

        assertFalse(decorator.compareAndSet(0, 2), "compareAndSet(0, 2)")
        assertEquals(1, decorator.value)
        assertEquals(1, stateChanged, "stateChanged")

        assertTrue(decorator.compareAndSet(1, 2), "compareAndSet(1, 2)")
        assertEquals(2, decorator.value)
        assertEquals(2, stateChanged, "stateChanged")

        decorator.onStateChanged(state = 0, fromState = 0)
        assertEquals(0, stateChanged, "stateChanged")
        assertEquals(2, decorator.value)

        // should be callable
        decorator.onUndeliveredIntent({}, wasResent = false)
        decorator.onUndeliveredSideEffect(sideEffect = 0, wasResent = false)
        assertFalse(decorator.onUnhandledError(AssertionError()))
        decorator.onClosed(AssertionError())

        assertFalse(intentSeen, "intentSeen")
        decorator.send { value = 3 }.join()
        assertEquals(3, stateChanged, "stateChanged")
        assertEquals(3, decorator.value)
        assertTrue(intentSeen, "intentSeen")

        decorator.emit { value = 4 }
        yield()
        assertEquals(4, stateChanged, "stateChanged")
        assertEquals(4, decorator.value)
        assertEquals(4, decorator.first())

        assertFalse(sideEffectSeen, "sideEffectSeen")
        decorator.send { postSideEffect(-1) }
        assertEquals(-1, decorator.sideEffectFlow.first())
        assertTrue(sideEffectSeen, "sideEffectSeen")

        decorator.send {
            sideJob {
                value = 5
            }
        }
        assertEquals(5, decorator.first { it == 5 })
        assertEquals(5, decorator.value)
        assertEquals(5, stateChanged, "stateChanged")
    }

    @Test
    fun interface_check2() = runUnitTest {
        var bootstrapped = false
        var bootstrapIntercepted = false

        val handler = FluxoIntentHandler<Int, Int>()
        val settings = FluxoSettings<FluxoIntent<Int, Int>, Int, Int>().apply {
            scope = backgroundScope
            lazy = true
            onStart {
                bootstrapped = true
                noOp()
            }
        }
        val store = FluxoStoreFactory.createForDecoration(initialState = 0, handler = handler, settings = settings)
        val decorator = object : StoreDecoratorBase<FluxoIntent<Int, Int>, Int, Int>(store) {
            override suspend fun onBootstrap(bootstrapper: Bootstrapper<FluxoIntent<Int, Int>, Int, Int>) {
                bootstrapIntercepted = true
                super.onBootstrap(bootstrapper)
            }
        }
        // Deliberately wrong usage
        store.init(decorator, settings)

        decorator.start().join()
        assertTrue(bootstrapped, "bootstrapped")
        assertTrue(bootstrapIntercepted, "bootstrapIntercepted")

        decorator.close()
        assertFalse(decorator.isActive, "decorator.isActive")
        assertFalse(store.isActive, "store.isActive")
    }
}
