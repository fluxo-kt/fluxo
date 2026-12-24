package kt.fluxo.tests

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.Dispatchers.Unconfined
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kt.fluxo.core.FluxoIntent
import kt.fluxo.core.FluxoRuntimeException
import kt.fluxo.core.FluxoSettings
import kt.fluxo.core.closeAndWait
import kt.fluxo.core.container
import kt.fluxo.core.intent
import kt.fluxo.core.intent.ChannelBasedIntentStrategy
import kt.fluxo.core.intent.IntentStrategy
import kt.fluxo.core.intent.IntentStrategy.InBox.ChannelLifo
import kt.fluxo.core.intent.IntentStrategy.InBox.Direct
import kt.fluxo.core.intent.IntentStrategy.InBox.Fifo
import kt.fluxo.core.intent.IntentStrategy.InBox.Lifo
import kt.fluxo.core.intent.IntentStrategy.InBox.Parallel
import kt.fluxo.core.intent.IntentStrategyScope
import kt.fluxo.core.internal.FluxoStore
import kt.fluxo.core.store
import kt.fluxo.core.updateState
import kt.fluxo.test.CoroutineScopeAwareTest
import kt.fluxo.test.TestLoggingStoreFactory
import kt.fluxo.test.runUnitTest
import kt.fluxo.test.testLog
import kotlin.coroutines.ContinuationInterceptor
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("SuspendFunctionOnCoroutineScope")
internal class IntentStrategyTest : CoroutineScopeAwareTest() {

    internal companion object {
        private const val DBG = 0

        private const val NUMBER_OF_ITEMS = 1000

        internal val ALL_STRATEGIES = arrayOf(
            Parallel,
            Direct,
            Fifo,
            Lifo,
            ChannelLifo(ordered = true),
            ChannelLifo(ordered = false),
            CustomStrategy, // Lifo-like custom strategy
        )

        internal val NonParallelDispatcher = Default.limitedParallelism(1)
    }

    /**
     * @TODO: Check for absence of undelivered intents for strategies that should always deliver and vice versa.
     */
    @Suppress("CyclomaticComplexMethod")
    private suspend fun CoroutineScope.intent_strategy_test(
        strategy: IntentStrategy.Factory,
        equal: Boolean = false,
        nonOrderedEqual: Boolean = false,
        generic: Boolean = false,
        parallel: Boolean = generic,
    ): List<Int> {
        val ints = IntArray(NUMBER_OF_ITEMS) { it }
        val lastValue = ints.last()

        val resLock = Mutex()
        val finishLock = Mutex(locked = true)

        val results = ArrayList<Int>(NUMBER_OF_ITEMS)
        val store = this.store(
            initialState = ints.first(),
            factory = if (DBG >= 3) TestLoggingStoreFactory() else null,
            handler = { intent: Int ->
                val resSize = resLock.withLock {
                    results.add(intent)
                    results.size
                }
                value = intent
                if (parallel) {
                    if (resSize == NUMBER_OF_ITEMS) {
                        finishLock.unlock()
                    }
                } else if (intent == lastValue) {
                    if (generic) delay(timeMillis = 25)
                    finishLock.unlock()
                }
            },
        ) { this.intentStrategy = strategy }
        if (DBG >= 1) testLog("Store created: $store")
        ints.forEach {
            if (it % 2 == 0) store.send(it) else store.emit(it)
        }

        // Wait till the processing finish
        if (DBG >= 1) testLog("All items sent, wait till the processing finish: $store")
        finishLock.withLock {}

        @Suppress("ComplexCondition")
        if ((generic || parallel) && (nonOrderedEqual || equal)) {
            if (DBG >= 1) testLog("Additional delay: $store")
            // TODO: Store.awaitIdle()
            while (results.size < NUMBER_OF_ITEMS) {
                delay(timeMillis = 10)
            }
        }
        if (DBG >= 1) testLog("Closing store: $store")
        store.closeAndWait()

        if (DBG >= 1) testLog("Store closed, start assertions: $store")
        if (equal || nonOrderedEqual) {
            assertEquals(NUMBER_OF_ITEMS, results.size, "unexpected results.size")
        }
        if (equal) {
            assertContentEquals(ints.asList(), results, "Expected to have all the results in the proper order")
        } else if (nonOrderedEqual) {
            assertEquals(NUMBER_OF_ITEMS, results.toHashSet().size, "results.toSet().size expected to be $NUMBER_OF_ITEMS")
            for (i in results.indices) {
                val num = results[i]
                assertTrue(num in ints, "$num not foound in results")
            }
        }

        return results
    }

    private fun t(testBody: suspend TestScope.() -> Unit): TestResult = runUnitTest(testBody = testBody)


    // region Fifo

    @Test
    fun fifo_test_scope() = t { fifo_test() }

    @Test
    fun fifo_background_scope() = t { backgroundScope.fifo_test() }

    @Test
    fun fifo_test_scope_plus_default_dispatcher() = t { (this + Default).fifo_test() }

    @Test
    fun fifo_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).fifo_test() }

    @Test
    fun fifo_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).fifo_test() }

    @Test
    fun fifo_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).fifo_test() }

    @Test
    fun fifo_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).fifo_test() }

    @Test
    fun fifo_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).fifo_test() }

    @Test
    fun fifo_generic_scope() = t { scope.fifo_test() }

    private suspend fun CoroutineScope.fifo_test() = intent_strategy_test(strategy = Fifo, equal = true)

    // endregion


    // region Lifo

    @Test
    fun lifo_test_scope() = t { lifo_test() }

    @Test
    fun lifo_background_scope() = t { backgroundScope.lifo_test() }

    @Test
    fun lifo_test_scope_plus_default_dispatcher() = t { (this + Default).lifo_test() }

    // TODO: Failed with "Last result should be presented. Expected <999>, actual <867>" :linuxX64Background
    //  https://github.com/fluxo-kt/fluxo/actions/runs/4774084419/jobs/8487545269#step:8:1139
    @Test
    fun lifo_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).lifo_test() }

    @Test
    fun lifo_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).lifo_test() }

    @Test
    fun lifo_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).lifo_test() }

    @Test
    fun lifo_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).lifo_test() }

    @Test
    fun lifo_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).lifo_test() }

    @Test
    fun lifo_generic_scope() = t { scope.lifo_test() }

    private suspend fun CoroutineScope.lifo_test() = lifo_test(strategy = Lifo)

    private suspend fun CoroutineScope.lifo_test(strategy: IntentStrategy.Factory) {
        val isUnconfined = coroutineContext[ContinuationInterceptor] == Unconfined
        val results = intent_strategy_test(strategy = strategy, equal = isUnconfined)
        val last = NUMBER_OF_ITEMS - 1
        assertTrue(last in results, "Last result should be presented ($last), but wasn't in ${results.size} results")
        if (isUnconfined) {
            return
        }
        assertTrue(results.size in 1..NUMBER_OF_ITEMS, "Can have cancelled intents with $strategy strategy")
    }

    // endregion


    // region ChannelLifo(ordered = true)

    @Test
    fun ordered_lifo_test_scope() = t { ordered_lifo_test() }

    @Test
    fun ordered_lifo_background_scope() = t { backgroundScope.ordered_lifo_test() }

    // TODO: AssertionError: Last result should be presented. Expected <999>, actual <991>.
    //  :macosX64BackgroundTest
    //   https://github.com/fluxo-kt/fluxo/actions/runs/4067858739/jobs/7005714035#step:8:1109
    @Test
    fun ordered_lifo_test_scope_plus_default_dispatcher() = t { (this + Default).ordered_lifo_test() }

    @Test
    fun ordered_lifo_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).ordered_lifo_test() }

    @Test
    fun ordered_lifo_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).ordered_lifo_test() }

    @Test
    fun ordered_lifo_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).ordered_lifo_test() }

    @Test
    fun ordered_lifo_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).ordered_lifo_test() }

    @Test
    fun ordered_lifo_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).ordered_lifo_test() }

    @Test
    fun ordered_lifo_generic_scope() = t { scope.ordered_lifo_test() }

    private suspend fun CoroutineScope.ordered_lifo_test() = lifo_test(strategy = ChannelLifo(ordered = true))

    // endregion


    // region ChannelLifo(ordered = false)

    @Test
    fun channel_lifo_test_scope() = t { channel_lifo_test() }

    @Test
    fun channel_lifo_background_scope() = t { backgroundScope.channel_lifo_test() }

    @Test
    fun channel_lifo_test_scope_plus_default_dispatcher() = t { (this + Default).channel_lifo_test() }

    @Test
    fun channel_lifo_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).channel_lifo_test() }

    // TODO: AssertionError: Last result should be presented. Expected <999>, actual <987>.
    //  linuxX64
    //  https://github.com/fluxo-kt/fluxo/actions/runs/4773710515/jobs/8486952812#step:10:750
    @Test
    fun channel_lifo_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).channel_lifo_test() }

    @Test
    fun channel_lifo_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).channel_lifo_test() }

    @Test
    fun channel_lifo_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).channel_lifo_test() }

    @Test
    fun channel_lifo_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).channel_lifo_test() }

    @Test
    fun channel_lifo_generic_scope() = t { scope.channel_lifo_test() }

    private suspend fun CoroutineScope.channel_lifo_test() = lifo_test(strategy = ChannelLifo(ordered = false))

    // endregion


    // region Parallel

    @Test
    fun parallel_test_scope() = t { parallel_test() }

    @Test
    fun parallel_background_scope() = t { backgroundScope.parallel_test() }

    @Test
    fun parallel_test_scope_plus_default_dispatcher() = t { (this + Default).parallel_test() }

    @Test
    fun parallel_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).parallel_test() }

    @Test
    fun parallel_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).parallel_test() }

    @Test
    fun parallel_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).parallel_test() }

    @Test
    fun parallel_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).parallel_test() }

    @Test
    fun parallel_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).parallel_test() }

    @Test
    fun parallel_generic_scope() = t {
        scope.parallel_test(generic = true)
    }

    private suspend fun CoroutineScope.parallel_test(generic: Boolean = false) {
        val isUnconfined = coroutineContext[ContinuationInterceptor] == Unconfined
        intent_strategy_test(strategy = Parallel, equal = isUnconfined, nonOrderedEqual = true, generic = generic, parallel = true)
    }

    // endregion


    // region Direct

    @Test
    fun direct_test_scope() = t { direct_test() }

    @Test
    fun direct_background_scope() = t { backgroundScope.direct_test() }

    @Test
    fun direct_test_scope_plus_default_dispatcher() = t { (this + Default).direct_test() }

    @Test
    fun direct_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).direct_test() }

    @Test
    fun direct_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).direct_test() }

    @Test
    fun direct_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).direct_test() }

    @Test
    fun direct_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).direct_test() }

    @Test
    fun direct_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).direct_test() }

    @Test
    fun direct_generic_scope() = t { scope.direct_test() }

    private suspend fun CoroutineScope.direct_test() = intent_strategy_test(strategy = Direct, equal = true)

    // endregion


    // region Custom input strategy
    // TODO: Test CustomFifoStrategy Fifo with resending and BufferOverflow.DROP_LATEST

    @Test
    fun custom_test_scope() = t { custom_test() }

    @Test
    fun custom_background_scope() = t { backgroundScope.custom_test() }

    @Test
    fun custom_test_scope_plus_default_dispatcher() = t { (this + Default).custom_test() }

    @Test
    fun custom_background_scope_plus_default_dispatcher() = t { (backgroundScope + Default).custom_test() }

    @Test
    fun custom_test_scope_plus_unconfined_dispatcher() = t { (this + Unconfined).custom_test() }

    @Test
    fun custom_background_scope_plus_unconfined_dispatcher() = t { (backgroundScope + Unconfined).custom_test() }

    // TODO: Flaky test?
    @Test
    fun custom_test_scope_plus_non_parallel_dispatcher() = t { (this + NonParallelDispatcher).custom_test() }

    // TODO: Flaky test?
    @Test
    fun custom_background_scope_plus_non_parallel_dispatcher() = t { (backgroundScope + NonParallelDispatcher).custom_test() }

    @Test
    fun custom_generic_scope() = t { scope.custom_test() }

    private suspend fun CoroutineScope.custom_test() = lifo_test(strategy = CustomStrategy)

    /** Custom strategy for testing customization mechanics. Works like 'Lifo'. */
    private object CustomStrategy : IntentStrategy.Factory {
        override fun toString() = "Custom"

        override fun <Intent, State> invoke(scope: IntentStrategyScope<Intent, State>): IntentStrategy<Intent, State> =
            CustomIntentStrategy(scope)

        @Suppress("JS_FAKE_NAME_CLASH")
        private class CustomIntentStrategy<Intent, State>(handler: IntentStrategyScope<Intent, State>) :
            ChannelBasedIntentStrategy<Intent, State>(handler, resendUndelivered = false) {
            override fun <Request> createQueue(onUndeliveredElement: ((Request) -> Unit)?): Channel<Request> =
                Channel(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST, onUndeliveredElement = onUndeliveredElement)

            override suspend fun launch() {
                requestsChannel.consumeAsFlow().collectLatest(::emit)
            }
        }
    }

    // endregion


    @Test
    fun intent_guardian_catches_a_lost_update_in_parallel_intents() = t {
        for (parallelStrategy in arrayOf(Direct, Parallel)) {
            val container = backgroundScope.container(0) {
                intentStrategy = parallelStrategy
                debugChecks = true
            }
            val hasRead = Mutex(locked = true)
            val otherIsDone = Mutex(locked = true)
            var error: Throwable? = null
            val stale = container.send {
                val before = value
                hasRead.unlock()
                otherIsDone.lock()
                error = assertFailsWith<FluxoRuntimeException> { value = before + 1 }
                // The atomic update and a write based on a fresh read are correct.
                updateState { it + 1 }
                value = value + 1
            }
            hasRead.lock()
            container.send { updateState { it + 10 } }.join()
            otherIsDone.unlock()
            stale.join()
            assertTrue("Lost update" in error?.message.orEmpty(), "$parallelStrategy: $error")
            assertEquals(12, container.value, "$parallelStrategy")
            container.closeAndWait()
        }
    }

    /** Two overlapping loads: neither result depends on the previous state, so a double refresh must not fail. */
    @Test
    fun intent_guardian_allows_overlapping_writes_that_read_nothing() = t {
        for (parallelStrategy in arrayOf(Direct, Parallel)) {
            val container = backgroundScope.container("initial") {
                intentStrategy = parallelStrategy
                debugChecks = true
            }
            val bothStarted = Mutex(locked = true)
            val first = container.send {
                updateState { "$it, loading" }
                bothStarted.lock()
                value = "first"
            }
            container.send {
                value = "loading"
                bothStarted.unlock()
                first.join()
                value = "second"
            }.join()
            assertEquals("second", container.value, "$parallelStrategy")
            assertTrue(container.isActive, "$parallelStrategy")
            container.closeAndWait()
        }
    }

    @Test
    fun intent_guardian_closes_the_intent_scope() = t {
        val intent: FluxoIntent<Int, *> = intent@{
            assertTrue(value in 0..1)
            sideJob(key = "${Random.nextLong()}") {
                // intent scope already closed.
                assertFailsWith<FluxoRuntimeException> { this@intent.noOp() }
                updateState { it + 1 }
            }
            // sideJob already declared
            assertFailsWith<FluxoRuntimeException> { noOp() }
        }
        val container = backgroundScope.container(0) {
            intentStrategy = Parallel
            debugChecks = true
            bootstrapper = intent
            optimized = false
            lazy = true
        }
        container.intent(intent)
        container.first { it == 2 }
        container.closeAndWait()
    }


    @Test
    fun strategy_launch_throws_error_if_not_implemented() = t {
        val handler = FluxoStore<Int, Int, Nothing>(
            initialState = 0,
            intentHandler = { value = it },
            conf = FluxoSettings.invoke(),
        )

        val strategy = object : IntentStrategy<Int, Int>(handler, isLaunchNeeded = false, parallelProcessing = false) {
            override fun queueIntent(intent: Int) = TODO()
        }

        assertFailsWith<NotImplementedError> {
            strategy.launch()
        }

        strategy.close()
        handler.close()
    }
}
