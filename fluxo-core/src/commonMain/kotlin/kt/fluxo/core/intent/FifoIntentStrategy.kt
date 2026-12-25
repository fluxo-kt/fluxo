package kt.fluxo.core.intent

/** @see IntentStrategy.InBox.Fifo */
internal object FifoIntentStrategy : IntentStrategy.Factory {

    override fun toString() = "Fifo"

    override fun <Intent, State> invoke(scope: IntentStrategyScope<Intent, State>): IntentStrategy<Intent, State> =
        ChannelBasedIntentStrategy(scope, resendUndelivered = true)
}
