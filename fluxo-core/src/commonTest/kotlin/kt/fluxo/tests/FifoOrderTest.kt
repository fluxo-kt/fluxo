package kt.fluxo.tests

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.yield
import kt.fluxo.core.closeAndWait
import kt.fluxo.core.container
import kt.fluxo.core.intent.IntentStrategy
import kt.fluxo.core.updateState
import kt.fluxo.test.runUnitTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** [IntentStrategy.Fifo] promises that an intent starts only after the previous one has finished, suspension included. */
internal class FifoOrderTest {

    @Test
    fun next_intent_waits_for_a_suspended_one() = runUnitTest {
        val gate = CompletableDeferred<Unit>()
        val log = ArrayList<String>()
        val container = backgroundScope.container(0) { intentStrategy = IntentStrategy.Fifo }
        val first = container.send {
            log += "first started"
            gate.await()
            log += "first finished"
            noOp()
        }
        val second = container.send {
            log += "second"
            noOp()
        }
        repeat(times = 5) { yield() }
        gate.complete(Unit)
        first.join()
        second.join()
        assertEquals(listOf("first started", "first finished", "second"), log)
        container.closeAndWait()
    }

    @Test
    fun cancelling_a_suspended_intent_keeps_later_updates() = runUnitTest {
        val container = backgroundScope.container(0) { intentStrategy = IntentStrategy.Fifo }
        val first = container.send {
            updateState { 1 }
            CompletableDeferred<Unit>().await()
        }
        val second = container.send { updateState { it + 10 } }
        repeat(times = 5) { yield() }
        first.cancel()
        second.join()
        // The cancelled intent is rolled back, then the next one applies to the restored state.
        assertEquals(10, container.value)
        container.closeAndWait()
    }
}
