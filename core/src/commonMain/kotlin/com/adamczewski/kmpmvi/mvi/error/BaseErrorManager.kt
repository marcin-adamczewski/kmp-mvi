/*
 * Copyright 2020 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.adamczewski.kmpmvi.mvi.error

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withTimeoutOrNull

public typealias ErrorManager = BaseErrorManager<UiError>

public class BaseErrorManager<E: MviError> {
    // Maximum of 3 errors are queued
    private val pendingErrors = Channel<E>(3, BufferOverflow.DROP_OLDEST)

    /**
     * The error currently shown by [errors], wrapped so that showing the same error instance
     * twice still yields two distinct entries. `null` when nothing is shown.
     */
    private val shownError = MutableStateFlow<Shown<E>?>(null)

    /**
     * A flow of [MviError]s to display in the UI, usually as snackbars. The flow will immediately
     * emit `null`, and will then emit errors sent via [addError], one at a time. An error is
     * removed (`null` is emitted) once [MviError.durationMs] has elapsed, or earlier when
     * [removeCurrentError] or [removeError] is called. Errors with [MviError.isIndefinite] set
     * have no timeout and are removed only by [removeCurrentError] or [removeError].
     *
     * The flow is meant to have a single collector at a time: pending errors are distributed
     * between collectors, not broadcast.
     */
    public val errors: Flow<E?> = flow {
        emit(null)

        pendingErrors.receiveAsFlow().collect { error ->
            val shown = Shown(error)
            shownError.value = shown
            try {
                emit(error)

                // Wait for either the timeout or a removal of this particular error.
                if (error.isIndefinite) {
                    shownError.first { it !== shown }
                } else {
                    withTimeoutOrNull(error.durationMs) { shownError.first { it !== shown } }
                }
            } finally {
                shownError.compareAndSet(shown, null)
            }

            // Remove the error
            emit(null)
        }
    }

    public suspend fun addError(error: E) {
        pendingErrors.send(error)
    }

    /**
     * Removes the error shown at the moment of the call, if any, and moves on to the next queued
     * error. Does nothing when no error is shown; it never affects errors shown later.
     *
     * Prefer [removeError] when reacting to the UI dismissing a specific error (snackbar swipe,
     * action click): the error may already have timed out and been replaced by the next one
     * by the time the dismissal arrives.
     */
    public fun removeCurrentError() {
        shownError.value = null
    }

    /**
     * Removes [error] only if it is the error currently shown (compared by identity).
     * A late call for an error that has already timed out or been removed has no effect.
     */
    public fun removeError(error: E) {
        val current = shownError.value ?: return
        if (current.error === error) {
            shownError.compareAndSet(current, null)
        }
    }

    private class Shown<E>(val error: E)
}
