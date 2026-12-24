package com.antonchuraev.homesearchchecklist.desingsystem.chrome

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The shell's bottom-chrome override stack: last registered wins, `null` is transparent, removal is
 * idempotent and scoped to its own registration.
 *
 * Run:
 *   ./gradlew :core:designsystem:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideStateTest"
 */
class BottomChromeOverrideStateTest {

    private val replaceA = BottomChrome.Replace {}
    private val replaceB = BottomChrome.Replace {}

    @Test
    fun noRegistrations_activeIsNull() {
        assertNull(BottomChromeOverrideState().active, "no override = the default plate")
    }

    @Test
    fun lastRegisteredWins() {
        val state = BottomChromeOverrideState()
        state.register(replaceA)
        state.register(BottomChrome.Hidden)

        assertEquals(BottomChrome.Hidden, state.active)
    }

    @Test
    fun nullRegistration_isTransparent_doesNotMaskOlderRequest() {
        val state = BottomChromeOverrideState()
        state.register(replaceA)
        state.register(null)

        assertEquals(replaceA, state.active)
    }

    @Test
    fun update_keepsPlaceInOrder() {
        val state = BottomChromeOverrideState()
        val older = state.register(replaceA)
        val newer = state.register(null)

        older.update(BottomChrome.Hidden)
        assertEquals(BottomChrome.Hidden, state.active, "older is the only non-null one")

        newer.update(replaceB)
        assertEquals(replaceB, state.active, "newer outranks older once it requests something")

        older.update(replaceA)
        assertEquals(replaceB, state.active, "updating the older one does not move it to the top")
    }

    @Test
    fun removeTop_revealsPrevious_removeLast_restoresDefault() {
        val state = BottomChromeOverrideState()
        val bottom = state.register(replaceA)
        val top = state.register(BottomChrome.Hidden)

        top.remove()
        assertEquals(replaceA, state.active)

        bottom.remove()
        assertNull(state.active)
    }

    @Test
    fun removeMiddle_keepsTop() {
        val state = BottomChromeOverrideState()
        state.register(replaceA)
        val middle = state.register(BottomChrome.Hidden)
        state.register(replaceB)

        middle.remove()

        assertEquals(replaceB, state.active)
    }

    @Test
    fun doubleRemove_isIdempotent_andDoesNotTouchOthers() {
        val state = BottomChromeOverrideState()
        state.register(replaceA)
        val second = state.register(replaceB)

        second.remove()
        second.remove()

        assertEquals(replaceA, state.active)
    }

    @Test
    fun replaceEquality_isLambdaIdentity() {
        val content: @androidx.compose.runtime.Composable () -> Unit = {}
        assertEquals(BottomChrome.Replace(content), BottomChrome.Replace(content))
    }

    @Test
    fun plateHeight_defaultsToZero_andTracksReports() {
        val state = BottomChromeOverrideState()
        assertEquals(0.dp, state.plateHeight)

        state.reportPlateHeight(144.dp)
        assertEquals(144.dp, state.plateHeight)

        state.reportPlateHeight(0.dp)
        assertEquals(0.dp, state.plateHeight)
    }
}
