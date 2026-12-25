package kt.fluxo.tests

import kotlinx.coroutines.channels.Channel
import kt.fluxo.core.FluxoSettings
import kt.fluxo.core.SideEffectStrategy
import kt.fluxo.core.container
import kt.fluxo.core.intent.IntentStrategy.InBox.Lifo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FluxoSettingsTest {
    @Test
    fun sideEffectsStrategy() {
        val s = FluxoSettings.DEFAULT.copy()
        assertEquals(Channel.BUFFERED, s.sideEffectBufferSize)
        val share = SideEffectStrategy.SHARE()
        s.sideEffectStrategy = share
        assertEquals(share, s.sideEffectStrategy)
        assertEquals(0, s.sideEffectBufferSize)
    }

    @Test
    fun exceptionHandler() {
        val container = container(Unit) {
            closeOnExceptions = false
            exceptionHandler = null
            assertFalse(closeOnExceptions)

            closeOnExceptions = true
            exceptionHandler = null
            assertTrue(closeOnExceptions)

            onError {}
            assertFalse(closeOnExceptions)
        }
        container.close()
    }

    @Test
    fun debugChecks() {
        val container = container(Unit) {
            closeOnExceptions = false
            debugChecks = true
            assertTrue(closeOnExceptions)
        }
        container.close()
    }

    @Test
    fun settings_copy() {
        val s = FluxoSettings.DEFAULT.copy()

        val share = SideEffectStrategy.SHARE()
        s.sideEffectStrategy = share
        s.intentStrategy = Lifo
        s.name = "test"

        assertEquals(share, s.sideEffectStrategy)
        assertEquals(0, s.sideEffectBufferSize)

        val c = s.copy()
        assertEquals(share, c.sideEffectStrategy)
        assertEquals(0, c.sideEffectBufferSize)
        assertEquals(Lifo, c.intentStrategy)
        assertEquals("test", c.name)
    }
}
