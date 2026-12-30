package com.antonchuraev.homesearchchecklist.feature.capture

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.datastore.api.KeptDraft
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunchRequests
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FirstInputOpenerTest {

    private val handoff = Handoff()
    private val launches = Launches()
    private val logger = Logger()
    private var inboxEmpty = true
    private val opener = FirstInputOpener(handoff, launches, { inboxEmpty }, logger)

    @Test
    fun textLeftOnTheFirstScreen_comesBack_andStaysKeptUntilTheFieldShowsIt() = runTest {
        handoff.draft = KeptDraft("Call Mum", "at:5")
        handoff.prompt = FirstInputPrompt.Armed
        opener.beforeHome(onboardingOff = false)
        assertEquals(ShellLaunch.OpenCapture("Call Mum", "at:5"), launches.pending.value)
        assertEquals(KeptDraft("Call Mum", "at:5"), handoff.draft)
    }

    @Test
    fun anOrdinaryLaunch_ofAnInstallFromBefore_opensNothing() = runTest {
        opener.beforeHome(onboardingOff = false)
        assertNull(launches.pending.value)
        assertEquals(FirstInputPrompt.None, handoff.prompt)
    }

    @Test
    fun afterSkip_theNextLaunchOpensTheField_once() = runTest {
        handoff.prompt = FirstInputPrompt.Armed
        opener.beforeHome(onboardingOff = false)
        assertEquals(ShellLaunch.OpenCapture(overDesk = true), launches.pending.value)
        launches.pending.value = null
        opener.beforeHome(onboardingOff = false)
        assertNull(launches.pending.value)
    }

    @Test
    fun afterSkip_anInboxWithATask_isLeftAlone_forGood() = runTest {
        handoff.prompt = FirstInputPrompt.Armed
        inboxEmpty = false
        opener.beforeHome(onboardingOff = false)
        assertNull(launches.pending.value)
        assertEquals(FirstInputPrompt.Done, handoff.prompt)
    }

    @Test
    fun withoutOnboarding_theFieldOpensAtOnce() = runTest {
        opener.beforeHome(onboardingOff = true)
        assertEquals(ShellLaunch.OpenCapture(), launches.pending.value)
        assertEquals(FirstInputPrompt.Done, handoff.prompt)
    }

    @Test
    fun whenTheMarkIsNotWritten_theFieldStaysClosed_andTheCauseIsLogged() = runTest {
        handoff.prompt = FirstInputPrompt.Armed
        handoff.failWrites = true
        opener.beforeHome(onboardingOff = false)
        assertNull(launches.pending.value)
        assertEquals<List<String>>(listOf("disk full"), logger.errors)
    }

    private class Handoff : CaptureHandoffRepository {
        var draft: KeptDraft? = null
        var prompt = FirstInputPrompt.None
        var failWrites = false
        override suspend fun keep(draft: KeptDraft) = write { this.draft = draft }
        override suspend fun kept() = draft
        override suspend fun drop() = write { draft = null }
        override suspend fun inputPrompt() = prompt
        override suspend fun setInputPrompt(prompt: FirstInputPrompt) = write { this.prompt = prompt }
        private fun write(block: () -> Unit) = if (failWrites) error("disk full") else block()
    }

    private class Launches : ShellLaunchRequests {
        override val pending = MutableStateFlow<ShellLaunch?>(null)
        override fun request(launch: ShellLaunch) {
            pending.value = launch
        }
        override fun consume(launch: ShellLaunch) {
            pending.compareAndSet(launch, null)
        }
    }

    private class Logger : AppLogger {
        val errors = mutableListOf<String>()
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += throwable?.message.orEmpty()
        }
    }
}
