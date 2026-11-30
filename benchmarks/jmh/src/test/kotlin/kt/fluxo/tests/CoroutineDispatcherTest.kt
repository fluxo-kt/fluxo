package kt.fluxo.tests

import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Unconfined
import kotlinx.coroutines.test.runTest
import kt.fluxo.core.intent.IntentStrategy.InBox.Parallel
import kt.fluxo.test.compare.fluxo.FluxoBenchmark
import org.junit.Ignore
import org.junit.Test
import java.lang.System.currentTimeMillis

@Suppress("InjectDispatcher")
class CoroutineDispatcherTest {
    private companion object {
        /**
         * How long each case repeats the benchmark to surface a freeze on that dispatcher.
         * fluxo-kmp-conf fails any unit case over 5 s (scaled by host load, TEST_CASE_TIME_LIMIT),
         * so a 10 s loop failed every quiet run and passed only on a loaded host; 2 s still runs
         * the benchmark many times and stays inside that budget with framework setup included.
         */
        private const val TIME_LIMIT_MILLIS = 2_000L
    }


    @Test
    fun fluxo__single_thread_context() = test {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = null, strategy = Parallel)
    }

    @Test
    fun fluxo__dispatchers_default() = test {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = Default, strategy = Parallel)
    }

    @Test
    fun fluxo__dispatchers_default_limited2() = test {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = Default.limitedParallelism(2), strategy = Parallel)
    }

    @Test
    fun fluxo__dispatchers_io() = test {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = IO, strategy = Parallel)
    }

    @Test
    fun fluxo__dispatchers_unconfined() = test {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = Unconfined, strategy = Parallel)
    }

    @Test
    @Ignore // TODO: fix freeze
    fun fluxo__test_dispatcher() = runTest {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = coroutineContext, strategy = Parallel)
    }

    @Test
    @Ignore // TODO: fix freeze
    fun fluxo__background_test_dispatcher() = runTest {
        FluxoBenchmark.mviReducerStaticIncrement(dispatcher = backgroundScope.coroutineContext, strategy = Parallel)
    }


    private inline fun test(callback: () -> Unit) {
        val start = currentTimeMillis()
        while (currentTimeMillis() - start < TIME_LIMIT_MILLIS) {
            callback()
        }
    }
}
