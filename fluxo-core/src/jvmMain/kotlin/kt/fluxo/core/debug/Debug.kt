package kt.fluxo.core.debug

import kt.fluxo.core.Store

// The JVM has no debug and release variants, so assertions (`-ea`) tell them apart: test runs enable them, production does
// not. A failed debug check closes the store, and the lost-update check depends on timing, so neither belongs in
// production by default. The price: a local run without `-ea` has no checks. kotlinx.coroutines picks its debug mode alike.
internal actual val DEBUG: Boolean = Store::class.java.desiredAssertionStatus()
