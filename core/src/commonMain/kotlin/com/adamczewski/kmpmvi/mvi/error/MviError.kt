package com.adamczewski.kmpmvi.mvi.error

public interface MviError {
    /** How long the error is shown before it is removed automatically. Ignored when [isIndefinite]. */
    public val durationMs: Long

    /**
     * When `true`, the error has no timeout and is shown until
     * [BaseErrorManager.removeCurrentError] or [BaseErrorManager.removeError] is called.
     */
    public val isIndefinite: Boolean get() = false
}
