package com.adamczewski.kmpmvi.mvi.error

import app.cash.turbine.test
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

class BaseErrorManagerTest {

    private fun error(durationMs: Long = DURATION, isIndefinite: Boolean = false) =
        UiError(durationMs = durationMs, isIndefinite = isIndefinite)

    @Test
    fun `emits null initially`() = runTest {
        ErrorManager().errors.test {
            assertNull(awaitItem())
            expectNoEvents()
        }
    }

    @Test
    fun `error is removed after durationMs`() = runTest {
        val sut = ErrorManager()
        val error = error()
        sut.errors.test {
            assertNull(awaitItem())

            sut.addError(error)
            assertSame(error, awaitItem())
            val shownAt = currentTime

            assertNull(awaitItem())
            assertEquals(DURATION, currentTime - shownAt)
        }
    }

    @Test
    fun `queue keeps at most 3 errors and drops the oldest`() = runTest {
        val sut = ErrorManager()
        val shown = error()
        val queued = List(4) { error() }
        sut.errors.test {
            assertNull(awaitItem())
            sut.addError(shown)
            assertSame(shown, awaitItem())

            queued.forEach { sut.addError(it) }

            assertNull(awaitItem())
            // queued[0] was dropped as the oldest pending error
            for (expected in queued.drop(1)) {
                assertSame(expected, awaitItem())
                assertNull(awaitItem())
            }
            expectNoEvents()
        }
    }

    @Test
    fun `removeCurrentError without shown error has no effect`() = runTest(timeout = 5.seconds) {
        val sut = ErrorManager()
        val error = error()
        sut.errors.test {
            assertNull(awaitItem())

            sut.removeCurrentError()

            sut.addError(error)
            assertSame(error, awaitItem())
            val shownAt = currentTime

            assertNull(awaitItem())
            assertEquals(DURATION, currentTime - shownAt)
        }
    }

    @Test
    fun `removeCurrentError hides shown error immediately and shows the next one`() = runTest {
        val sut = ErrorManager()
        val first = error()
        val second = error()
        sut.errors.test {
            assertNull(awaitItem())
            sut.addError(first)
            sut.addError(second)
            assertSame(first, awaitItem())

            advanceTimeBy(DURATION / 2)
            val removedAt = currentTime
            sut.removeCurrentError()

            assertNull(awaitItem())
            assertSame(second, awaitItem())
            assertEquals(removedAt, currentTime)

            assertNull(awaitItem())
            assertEquals(DURATION, currentTime - removedAt)
        }
    }

    @Test
    fun `late removal of an error that already timed out does not hide the next error`() = runTest {
        val sut = ErrorManager()
        val first = error()
        val second = error()
        sut.errors.test {
            assertNull(awaitItem())
            sut.addError(first)
            sut.addError(second)
            assertSame(first, awaitItem())

            // first error times out on its own...
            advanceTimeBy(DURATION)
            runCurrent()
            assertNull(awaitItem())
            assertSame(second, awaitItem())
            val shownAt = currentTime

            // ...and the UI dismissal of the first one arrives late.
            sut.removeError(first)

            expectNoEvents()
            assertNull(awaitItem())
            assertEquals(DURATION, currentTime - shownAt)
        }
    }

    @Test
    fun `removeError hides the error when it is the shown one`() = runTest {
        val sut = ErrorManager()
        val error = error()
        sut.errors.test {
            assertNull(awaitItem())
            sut.addError(error)
            assertSame(error, awaitItem())

            sut.removeError(error)

            assertNull(awaitItem())
            assertEquals(0L, currentTime)
        }
    }

    @Test
    fun `indefinite error stays until removed`() = runTest {
        val sut = ErrorManager()
        val error = error(isIndefinite = true)
        sut.errors.test {
            assertNull(awaitItem())
            sut.addError(error)
            assertSame(error, awaitItem())

            advanceTimeBy(DURATION * 100)
            expectNoEvents()

            sut.removeCurrentError()
            assertNull(awaitItem())
        }
    }

    private companion object {
        const val DURATION = 1_000L
    }
}
