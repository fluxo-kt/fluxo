package kt.fluxo.tests

import kt.fluxo.data.FluxoResult
import kt.fluxo.data.FluxoResult.Companion.cached
import kt.fluxo.data.FluxoResult.Companion.empty
import kt.fluxo.data.FluxoResult.Companion.failure
import kt.fluxo.data.FluxoResult.Companion.loading
import kt.fluxo.data.FluxoResult.Companion.notLoaded
import kt.fluxo.data.FluxoResult.Companion.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FluxoResultTest {
    @Test
    fun not_loaded_state() {
        notLoaded().assertState("NotLoaded", null, notLoaded = true, empty = true)
        notLoaded(value = null).assertState("NotLoaded", null, notLoaded = true, empty = true)
        notLoaded("Value").assertState("NotLoaded(Value)", "Value", notLoaded = true)
        notLoaded(emptyList<Nothing>()).assertState("NotLoaded([])", emptyList<Nothing>(), notLoaded = true, empty = true)
        notLoaded("").assertState("NotLoaded()", "", notLoaded = true, empty = true)
    }

    @Test
    fun cached_state() {
        cached(value = null).assertState("Cached", null, cached = true, success = true, empty = true)
        cached("Value").assertState("Cached(Value)", "Value", cached = true, success = true)
    }

    @Test
    fun loading_state() {
        loading().assertState("Loading", null, loading = true, empty = true)
        loading(value = null).assertState("Loading", null, loading = true, empty = true)
        loading("Value").assertState("Loading(Value)", "Value", loading = true, success = true)
    }

    @Test
    fun empty_state() {
        empty().assertState("Empty", null, empty = true, success = true)
        empty(value = null).assertState("Empty", null, empty = true, success = true)
        empty("Value").assertState("Empty(Value)", "Value", empty = true, success = true)
        assertEquals(empty(), empty(value = null))
        assertEquals(empty(), success(value = null))
    }

    @Test
    fun success_state() {
        success("Value").assertState("Success(Value)", "Value", success = true)
        success(value = null).assertState("Empty", null, empty = true, success = true)
    }

    @Test
    fun failed_state() {
        failure(null).assertState("Failure", null, failure = true, empty = true)
        failure(error = null, value = "Value").assertState("Failure(Value)", "Value", failure = true)

        val error = RuntimeException("Message")
        failure(error, "Value").assertState("Failure(Value, $error)", "Value", failure = true, error = error)
        failure(error).assertState("Failure($error)", null, failure = true, empty = true, error = error)

        // An error alone makes a failure, whatever the flags say.
        FluxoResult(null, error, 0).assertState("Failure($error)", null, failure = true, error = error)
    }

    /** Every property not named by the caller must be off. */
    private fun FluxoResult<*>.assertState(
        text: String,
        value: Any?,
        notLoaded: Boolean = false,
        cached: Boolean = false,
        loading: Boolean = false,
        empty: Boolean = false,
        success: Boolean = false,
        failure: Boolean = false,
        error: Throwable? = null,
    ) {
        assertEquals(text, toString())
        assertEquals(value, this.value, text)
        assertSame(error, this.error, text)
        assertEquals(notLoaded, isNotLoaded, "$text: isNotLoaded")
        assertEquals(cached, isCached, "$text: isCached")
        assertEquals(loading, isLoading, "$text: isLoading")
        assertEquals(empty, isEmpty, "$text: isEmpty")
        assertEquals(success, isSuccess, "$text: isSuccess")
        assertEquals(failure, isFailure, "$text: isFailure")
        assertEquals(failure, isFailed, "$text: isFailed")
    }


    @Test
    fun auto_detection_of_empty_collections() {
        for (it in arrayOf<Collection<Any?>>(
            emptyList(),
            mutableListOf(),
            arrayListOf(),
            emptySet(),
            mutableSetOf(),
            emptyMap<Any, Any>().keys,
            emptyMap<Any, Any>().values,
            mutableMapOf<Any, Any>().entries,
        ).flatMap(::packAsData)) {
            assertTrue(it.isEmpty)
            assertNull(it.error)
            assertTrue(it.value.isEmpty())
        }

        for (it in arrayOf<Collection<Any?>>(
            listOf(""),
            mutableListOf(""),
            arrayListOf(""),
            setOf(""),
            mutableSetOf(""),
            mapOf("" to "").values,
            mutableMapOf("" to "").entries,
        ).flatMap(::packAsNotEmptyData)) {
            assertFalse(it.isEmpty)
            assertNull(it.error)
            assertFalse(it.value.isEmpty())
        }
    }

    @Test
    fun auto_detection_of_empty_char_sequences() {
        for (it in arrayOf<CharSequence>(
            "",
            StringBuilder(),
        ).flatMap(::packAsData)) {
            assertTrue(it.isEmpty)
            assertNull(it.error)
            assertTrue(it.value.isEmpty())
        }

        for (it in arrayOf<CharSequence>(
            "a",
            StringBuilder("a"),
        ).flatMap(::packAsNotEmptyData)) {
            assertFalse(it.isEmpty)
            assertNull(it.error)
            assertFalse(it.value.isEmpty())
        }
    }

    @Test
    fun auto_detection_of_empty_null() {
        for (it in arrayOfNulls<Any>(1).flatMap(::packAsData)) {
            assertTrue(it.isEmpty)
            assertNull(it.error)
            assertNull(it.value)
        }
    }

    private fun <T> packAsData(it: T) = listOf(
        notLoaded(it),
        empty(it),
        cached(it),
        loading(it),
        success(it),
        failure(null, it),
    )

    private fun <T> packAsNotEmptyData(it: T) = listOf(
        notLoaded(it),
        cached(it),
        loading(it),
        success(it),
        failure(null, it),
    )
}
