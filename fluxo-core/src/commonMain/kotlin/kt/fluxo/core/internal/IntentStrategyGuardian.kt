/*
 * Contains code or documentation adapted from Ballast (https://github.com/copper-leaf/ballast), changed for Fluxo.
 * Copyright (c) 2021, Copper Leaf. BSD 3-Clause License: see NOTICE.
 */

package kt.fluxo.core.internal

import kotlinx.atomicfu.atomic
import kt.fluxo.common.annotation.InternalFluxoApi
import kt.fluxo.core.FluxoRuntimeException
import kt.fluxo.core.Store
import kt.fluxo.core.debug.debugClassName
import kt.fluxo.core.debug.debugIntentLabel
import kotlin.contracts.contract

/**
 * A Guardian protects the integrity of the [Store] state against potential problems,
 * especially with race conditions due to parallel processing.
 *
 * With [parallelProcessing], it also catches lost updates: see [checkNoLostUpdate].
 */
@InternalFluxoApi
@Suppress("TooManyFunctions")
internal class IntentStrategyGuardian(
    private val parallelProcessing: Boolean,
    private val isBootstrap: Boolean,
    private val intent: Any?,
    private val handler: Any,
) {
    private val sideJobPosted = atomic(false)
    private val usedProperly = atomic(false)
    private val closed = atomic(false)

    /** State this handler has read since its last write, or [NOT_READ]. Tracked only for [parallelProcessing]. */
    private val readState = atomic<Any?>(NOT_READ)

    /** Remembers the [state] the next plain write may be based on. */
    fun onStateRead(state: Any?) {
        if (parallelProcessing) {
            readState.value = state
        }
    }

    /**
     * Forgets the read: `value = Loading; …; value = Loaded(data)` depends on no earlier state, so two overlapping loads
     * are correct. The price: a value kept from before the first write and used in a later one is not caught.
     */
    fun onStateWritten() {
        if (parallelProcessing) {
            readState.value = NOT_READ
        }
    }

    /**
     * Checks a plain write (`value = …`) against the [current] state.
     *
     * In a parallel strategy another intent can change the state between this handler's read and its write, and the
     * plain write would silently erase that change. Only an actual loss fails: a state still equal to the one read, an
     * atomic `updateState`, and a write after no read are all correct.
     */
    fun checkNoLostUpdate(current: Any?) {
        val read = readState.value
        check(read === NOT_READ || read == current) {
            "Lost update: the state was changed by another intent after this one had read it, and `value = …` would erase " +
                "that change. Use `updateState { }`, which reads and writes atomically.$info"
        }
    }

    fun checkStateAccess() {
        checkNotClosed()
        checkNoSideJobs()
        usedProperly.value = true
    }

    fun checkStateUpdate() = checkStateAccess()

    /** @TODO Better naming? */
    fun checkPostSideEffect() {
        checkNotClosed()
        checkNoSideJobs()
        usedProperly.value = true
    }

    fun checkEmitIntent() = checkPostSideEffect()

    fun checkNoOp() {
        checkNotClosed()
        checkNoSideJobs()
        usedProperly.value = true
    }

    fun checkSideJob() {
        checkNotClosed()
        sideJobPosted.value = true
        usedProperly.value = true
    }

    fun close() {
        checkNotClosed()
        checkUsedProperly()
        closed.value = true
    }


    private fun checkNotClosed() {
        check(!closed.value) {
            val scope = if (isBootstrap) "BootstrapperScope" else "StoreScope"
            "This $scope has already been closed. Are yoy trying to use it from the sideJob?$info"
        }
    }

    private fun checkNoSideJobs() {
        check(!sideJobPosted.value) {
            val handler = if (isBootstrap) "Bootstrapper" else "IntentHandler"
            "`sideJob { }` blocks must be the last statements of the $handler$info"
        }
    }

    private fun checkUsedProperly() {
        check(usedProperly.value) {
            val handler = if (isBootstrap) "Bootstrapper" else "IntentHandler"
            "$handler behavior was not safe. To ensure you're following the proper model, check that any " +
                "side job executed in a `sideJob { }` block. Call `noOp()` method method to explicitly mark " +
                "$handler that doesn't do anything with Store.$info"
        }
    }

    private val info: String
        get() {
            val name = try {
                handler.debugClassName()
            } catch (_: Throwable) {
                "$handler"
            }
            return when {
                isBootstrap -> if (name.isNullOrEmpty()) "" else " ($name)"

                else -> {
                    val label = debugIntentLabel(intent)
                    if (name.isNullOrEmpty()) " (intent=$label)" else " (intent=$label; $name)"
                }
            }
        }

    private inline fun check(value: Boolean, lazyMessage: () -> String) {
        contract {
            returns() implies value
        }
        if (!value) {
            throw FluxoRuntimeException(lazyMessage(), cause = null)
        }
    }

    private companion object {
        private val NOT_READ = Any()
    }
}
