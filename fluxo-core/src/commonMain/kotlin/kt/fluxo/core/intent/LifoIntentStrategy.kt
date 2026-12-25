package kt.fluxo.core.intent

import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.EmptyCoroutineContext

/** @see IntentStrategy.InBox.Lifo */
internal object LifoIntentStrategy : IntentStrategy.Factory {

    override fun toString() = "Lifo"

    override fun <Intent, State> invoke(scope: IntentStrategyScope<Intent, State>): IntentStrategy<Intent, State> = Lifo(scope)

    private class Lifo<in Intent, State>(handler: IntentStrategyScope<Intent, State>) :
        IntentStrategy<Intent, State>(
            handler = handler,
            isLaunchNeeded = false,
            // The next intent can start without waiting for the end of the earlier one, so mark the strategy as parallel.
            parallelProcessing = true,
        ) {

        private val previousJob = atomic<Job?>(null)

        override fun queueIntent(intent: Intent): Job {
            var old = previousJob.value
            old?.cancel()
            val newJob = handler.launch(context = EmptyCoroutineContext, start = CoroutineStart.DEFAULT) {
                executeIntent(intent, null)
            }
            while (true) {
                if (previousJob.compareAndSet(old, newJob)) {
                    return newJob
                }
                old = previousJob.value
                old?.cancel()
            }
        }

        override fun close() {
            previousJob.value?.cancel()
            previousJob.value = null
        }
    }
}
