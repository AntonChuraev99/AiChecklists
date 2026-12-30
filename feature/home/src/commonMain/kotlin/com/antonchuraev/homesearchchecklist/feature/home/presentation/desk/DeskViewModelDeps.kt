package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.lifecycle.SavedStateHandle
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingLanding
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEvent
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDeps
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.flow.Flow

/**
 * The desk's optional collaborators, grouped so the ViewModel's constructor stays readable and the
 * hand-built test ViewModels need none of them. Each null / default disables exactly its feature, and
 * never silently: every entry point still answers the user (see the call sites in [DeskViewModel]).
 *
 * @property widgetPinner launcher pin port (Android override in `androidAppModule`; elsewhere "unsupported").
 * @property exportSupported the platform has launcher widgets — shows "Add to home screen" and the
 *   one-time pin offer (`isWidgetSupported()` on Android, false on web/iOS).
 * @property syncEvents layout-sync events that outlive the screen (`RestoredFromAccount` Undo).
 * @property widgetOfferGate the ONE widget offer per install, shared with `App.kt`'s promo.
 * @property exampleCreator the gallery's "Use" path, for virtual Examples.
 * @property canCreateChecklist the Free checklist limit (Remote Config, through `GetUserLimitsUseCase`)
 *   checked before materialising an Example; null = no gate wired (tests).
 * @property savedState edit mode + selection + the open item sheet across process death.
 * @property landing onboarding Q2's own item, shown with Undo on the first desk visit.
 * @property itemSheet the shared item sheet's ports (attachments, calendar, limits).
 * @property waitsForVisit true = the ViewModel may be created before anyone opens the desk (the Home tab
 *   builds the page ahead): one-time news ([landing], `RestoredFromAccount`) is taken only while it is visible.
 * @property ai making AI widgets; null, or not [DeskAiDeps.available] = no entry shows. Kept ones are drawn either way.
 * @property captureQuestion "When should I remind you?" about the last task: the same question the list shows.
 * @property hints told what the user did on the desk; also holds the one offer per day the pin offer obeys.
 */
class DeskViewModelDeps(
    val widgetPinner: DeskWidgetPinner = UnsupportedDeskWidgetPinner,
    val exportSupported: Boolean = false,
    val syncEvents: DeskSyncEventRelay? = null,
    val widgetOfferGate: WidgetOfferGate? = null,
    val exampleCreator: StarterChecklistCreator? = null,
    val canCreateChecklist: (suspend () -> Boolean)? = null,
    val savedState: SavedStateHandle? = null,
    val landing: DeskOnboardingLanding? = null,
    val itemSheet: DeskItemSheetDeps = DeskItemSheetDeps(),
    val waitsForVisit: Boolean = false,
    val ai: DeskAiDeps? = null,
    val hints: HomeHintJournal? = null,
    val captureQuestion: CaptureQuestionHolder? = null,
)

/**
 * The ports the shared item sheet needs on the desk — the same ones the Inbox gets from Koin. A null
 * port is a hand-built test ViewModel; the sheet then answers that row with its failure message
 * (attachment "could not load", calendar "no app") instead of a dead tap.
 *
 * @property userLimits premium + attachment quota (Remote Config through `GetUserLimitsUseCase`).
 */
class DeskItemSheetDeps(
    val attachmentStorage: AttachmentStoragePort? = null,
    val calendarEventLauncher: CalendarEventLauncher? = null,
    val userLimits: Flow<UserLimits>? = null,
    val exactAlarm: suspend () -> Unit = {},
    val fullScreenAsk: FullScreenAsk? = null,
)

/** No storage wired: every store "fails", which the sheet reports as `attachment_load_error`. */
internal object UnavailableAttachmentStorage : AttachmentStoragePort {
    override suspend fun storeAttachment(
        sourcePath: String,
        fillId: Long,
        itemId: String,
        attachmentId: String,
        originalFileName: String,
    ): String? = null

    override suspend fun deleteAttachment(path: String) = Unit
    override suspend fun deleteAttachmentsFor(fillId: Long, itemId: String) = Unit
    override suspend fun deleteAttachmentsForFill(fillId: Long) = Unit
    override suspend fun probeImage(path: String, mimeType: String?): Pair<Int?, Int?> = null to null
    override suspend fun sizeOf(path: String): Long = 0L
}

/** No calendar wired: the export reports `calendar_app_not_found`. */
internal object UnavailableCalendarLauncher : CalendarEventLauncher {
    override fun addEvent(event: CalendarEvent): Boolean = false
}
