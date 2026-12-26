package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.inbox_open_project_action
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.attachment_premium_limit_reached_snackbar
import aichecklists.core.designsystem.generated.resources.desk_edit_section_brief
import aichecklists.core.designsystem.generated.resources.desk_gallery_choose_list
import aichecklists.core.designsystem.generated.resources.desk_overflow_settings
import aichecklists.core.designsystem.generated.resources.desk_projects_empty_title
import aichecklists.core.designsystem.generated.resources.desk_projects_new
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.rememberDeskLocalUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.stringRes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.rememberQuestionSlot
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetHost

/**
 * Route of the Home desk — the v2 first tab when `home_view = desk` (FEATURE_SPEC §6). Public because
 * App.kt mounts it from the Inbox tab entry. [DeskScreen] stays stateless.
 *
 * @param onAddItem "+ Add for today/tomorrow", "Set a reminder" and the like: the shell raises its
 *   capture dock (the desk owns no input of its own yet). The day the item is FOR, null = no date.
 * @param onOpenProjects the Projects tab.
 * @param header the Home tab's shared header, fed from here; the desk draws none of its own.
 */
@Composable
fun DeskRoute(
    onAddItem: (DeskHeroDay?) -> Unit,
    onOpenProjects: () -> Unit,
    modifier: Modifier = Modifier,
    header: HomeHeaderHost? = null,
    viewModel: DeskViewModel = koinViewModel(),
    /** Analytics `source` of the credits chip on the desk's line; null draws no chip. */
    creditsSource: String? = null,
) {
    val screenState = viewModel.screenState.collectAsStateWithLifecycle(homePageStateOwner())
    val state by screenState
    val local = rememberDeskLocalUi()
    val scroll = rememberScrollState()
    if (header != null) {
        val handles = remember(viewModel) { HomeDeskHeader(screenState, local, scroll, viewModel::sendIntent) }
        DisposableEffect(header, handles) {
            header.desk = handles
            onDispose { if (header.desk === handles) header.desk = null }
        }
        // The tap that opened the desk came from its header: start where that header is.
        LaunchedEffect(header.deskToTop) {
            if (!header.deskToTop) return@LaunchedEffect
            scroll.scrollTo(0)
            header.deskToTop = false
        }
    }
    val navigator: AppNavigator = koinInject()
    val attachmentOpener: AttachmentOpener = koinInject()
    val snackbarHostState = remember { SnackbarHostState() }
    var exportManualVisible by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val ownSheetOpen = settingsOpen || exportManualVisible
    val question = rememberQuestionSlot(viewModel.captureQuestion)
    SideEffect {
        header?.desk?.ownSheetOpen = ownSheetOpen
        header?.desk?.questionShown = question?.busy == true
        header?.desk?.snackbar = snackbarHostState
    }
    val latestOnAddItem by rememberUpdatedState(onAddItem)
    val latestOnOpenProjects by rememberUpdatedState(onOpenProjects)

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.sendIntent(DeskIntent.Started(DeskVisitSource.Tab)) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.sendIntent(DeskIntent.Stopped) }
    // Switching to the list stops this page's own lifecycle ([HomePageHost]), and the next visit counts as a
    // new one. Leaving the tab leaves composition without ON_STOP; the ViewModel outlives that too.
    DisposableEffect(viewModel) { onDispose { viewModel.sendIntent(DeskIntent.Stopped) } }

    WhilePageShown {
        // What the desk had open does not come back with it; the shared state object outlives the visit.
        DisposableEffect(local) { onDispose { local.value = DeskLocalUi() } }
        LaunchedEffect(viewModel) {
            viewModel.sideEffect.collect { effect ->
                when (effect) {
                    is DeskSideEffect.OpenChecklist -> {
                        val fillId = effect.fillId
                        if (fillId != null) navigator.navigateToFillDetail(fillId) else navigator.navigateToChecklistDetail(effect.checklistId)
                    }
                    // INTERIM (no desk capture surface yet): the shell's capture dock takes the new item.
                    DeskSideEffect.OpenReminderPlanner -> latestOnAddItem(DeskHeroDay.Today)
                    is DeskSideEffect.ShowSheetMessage -> snackbarHostState.showSnackbar(getString(effect.text))
                    is DeskSideEffect.ShowAttachmentLimit -> snackbarHostState.showSnackbar(
                        getPluralString(Res.plurals.attachment_premium_limit_reached_snackbar, effect.freeLimit, effect.freeLimit),
                    )
                    is DeskSideEffect.OpenAttachmentExternally -> attachmentOpener.openExternally(effect.path, effect.mimeType)
                    is DeskSideEffect.OpenPaywall -> navigator.navigateToPaywall(effect.source)
                    is DeskSideEffect.OpenAddItem -> latestOnAddItem(effect.day)
                    is DeskSideEffect.OpenCalendar -> navigator.navigateToCalendar()
                    is DeskSideEffect.OpenAnalyze ->
                        navigator.navigateToAnalyzeWithInput(effect.kind.toInputKind(), AiEntrySource.DESK_CAPTURE)
                    DeskSideEffect.OpenProjects -> latestOnOpenProjects()
                    DeskSideEffect.OpenNewProject -> navigator.navigateToCreateChecklistScreen()
                    DeskSideEffect.OpenHomeSettings -> settingsOpen = true
                    DeskSideEffect.ShowExportManual -> exportManualVisible = true
                    DeskSideEffect.OpenChecklistLimit -> navigator.navigateToPaywall(PAYWALL_SOURCE_DESK_EXAMPLE)
                    is DeskSideEffect.ShowMessage -> snackbarHostState.showSnackbar(getString(effect.message.stringRes()))
                    // The shell follows HomeViewHolder; nothing to do here.
                    is DeskSideEffect.OpenInbox -> Unit
                    // Export wiring lands in milestone B; the menu item is hidden until then.
                    is DeskSideEffect.RequestPinWidget -> exportManualVisible = true
                }
            }
        }
    }

    val actions = remember(viewModel) {
        DeskItemActions(
            onTaskToggle = { task, checked ->
                val fillId = task.fillId
                if (fillId != null) {
                    viewModel.sendIntent(DeskIntent.ToggleItem(task.checklistId, fillId, task.item.id, checked, DeskItemSurface.Today))
                } else {
                    viewModel.sendIntent(DeskIntent.OpenChecklist(task.checklistId, null))
                }
            },
            onWeekTaskToggle = { task, checked ->
                val fillId = task.fillId
                if (fillId != null) {
                    viewModel.sendIntent(DeskIntent.ToggleItem(task.checklistId, fillId, task.item.id, checked, DeskItemSurface.Week))
                } else {
                    viewModel.sendIntent(DeskIntent.OpenChecklist(task.checklistId, null))
                }
            },
            onTaskOpen = { task -> viewModel.sendIntent(task.openIntent()) },
            onChecklistRowToggle = { tileId, checklistId, item, checked ->
                val fillId = viewModel.checklistTileFill(tileId)
                if (fillId != null) {
                    viewModel.sendIntent(DeskIntent.ToggleItem(checklistId, fillId, item.id, checked, DeskItemSurface.Checklist))
                } else {
                    viewModel.sendIntent(DeskIntent.OpenChecklist(checklistId, null))
                }
            },
            onChecklistRowOpen = { tileId, checklistId, item ->
                val fillId = viewModel.checklistTileFill(tileId)
                viewModel.sendIntent(
                    if (fillId != null) {
                        DeskIntent.OpenItem(DeskItemSheetTarget(checklistId, fillId, item.id))
                    } else {
                        DeskIntent.OpenChecklist(checklistId, null)
                    },
                )
            },
            onReminderDone = { reminder ->
                val fillId = reminder.task.fillId
                if (fillId != null) {
                    viewModel.sendIntent(DeskIntent.MarkReminderDone(reminder.task.checklistId, fillId, reminder.task.item.id))
                } else {
                    viewModel.sendIntent(DeskIntent.OpenChecklist(reminder.task.checklistId, null))
                }
            },
            onReminderChangeTime = { reminder ->
                val fillId = reminder.task.fillId
                viewModel.sendIntent(
                    if (fillId != null) {
                        DeskIntent.ChangeReminderTime(DeskItemSheetTarget(reminder.task.checklistId, fillId, reminder.task.item.id))
                    } else {
                        DeskIntent.OpenChecklist(reminder.task.checklistId, null)
                    },
                )
            },
            onChooseList = { tileId -> viewModel.sendIntent(DeskIntent.OpenListPicker(DeskListPickTarget.Rebind(tileId))) },
            onAddListTile = { kind, size -> viewModel.sendIntent(DeskIntent.OpenListPicker(DeskListPickTarget.NewTile(kind, size))) },
            // Voice entries are not rendered while voiceEditAvailable = false (epic step 5).
            onVoiceEdit = {},
        )
    }

    // Back order (emulator pass 11-29): the topmost overlay closes itself — the tile menu (DeskScreen's
    // own handler, composed after this one so it wins), the sheets (modal windows) — then edit mode
    // exits, and only then the system default. Registered BEFORE DeskScreen on purpose.
    PageBackHandler(enabled = (state as? DeskScreenState.Content)?.editMode != null) {
        viewModel.sendIntent(DeskIntent.ExitEdit)
    }

    Box(modifier.fillMaxSize()) {
        DeskScreen(
            state = state,
            onIntent = viewModel::sendIntent,
            actions = actions,
            local = local,
            scroll = scroll,
            header = header,
            creditsSource = creditsSource,
            question = question,
            exportManualVisible = exportManualVisible,
            onExportManualDismiss = { exportManualVisible = false },
            itemSheet = { DeskItemSheet(state as? DeskScreenState.Content, viewModel::sendIntent) },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }

    WhilePageShown {
        viewModel.captureQuestion?.let { CaptureQuestionHost(it, CaptureQuestionSurface.Desk, snackbarHostState, offersPlan = true) }
        val content = state as? DeskScreenState.Content
        content?.listPicker?.let { picker ->
            DeskListPickerSheet(
                picker = picker,
                onPick = { viewModel.sendIntent(DeskIntent.PickList(it)) },
                onNewProject = {
                    viewModel.sendIntent(DeskIntent.DismissListPicker)
                    viewModel.sendIntent(DeskIntent.NewProject)
                },
                onDismiss = { viewModel.sendIntent(DeskIntent.DismissListPicker) },
            )
        }
        if (settingsOpen && content != null) {
            DeskHomeSettingsSheet(
                briefEnabled = content.briefEnabled,
                onBriefChange = { viewModel.sendIntent(DeskIntent.SetBriefEnabled(it)) },
                onDismiss = { settingsOpen = false },
            )
        }
    }
}

/**
 * The shared v1 item sheet on the desk — [ItemSheetHost], the SAME host the Inbox uses, so every row
 * (reminder, note, rename, links, attachments, priority, delete) behaves identically. Its Project row opens
 * the list, except for the system Inbox (it has no detail screen).
 *
 * Shows nothing until the row is read ([DeskScreenState.Content.itemSheetUi] null for those frames).
 */
@Composable
private fun DeskItemSheet(content: DeskScreenState.Content?, onIntent: (DeskIntent) -> Unit) {
    val ui = content?.itemSheetUi ?: return
    ItemSheetHost(
        ui = ui,
        onAction = { onIntent(DeskIntent.ItemSheet(it)) },
        telegramSurface = AnalyticsEvents.Telegram.SURFACE_ITEM,
        onCheckedChange = content.itemSheet?.let { target ->
            { checked ->
                onIntent(DeskIntent.CloseItemSheet)
                onIntent(DeskIntent.ToggleItem(target.checklistId, target.fillId, target.fillItemId, checked, DeskItemSurface.Sheet))
            }
        },
        onAlarmChange = { onIntent(DeskIntent.ItemSheetAlarm(it)) },
        project = content.itemSheetProject?.copy(clickLabel = stringResource(Res.string.inbox_open_project_action)),
        onProjectClick = if (content.itemSheetCanOpenList) ({ onIntent(DeskIntent.OpenItemSheetList) }) else null,
    )
}

/** The fill a Checklist tile's rows live in (its rows carry no fill id of their own). */
private fun DeskViewModel.checklistTileFill(tileId: Long): Long? =
    (((screenState.value as? DeskScreenState.Content)?.tiles?.get(tileId) as? DeskTileContent.Ready)?.data as? DeskTileData.Checklist)?.fillId

private fun DeskTask.openIntent(): DeskIntent {
    val fillId = fillId ?: return DeskIntent.OpenChecklist(checklistId, null)
    return DeskIntent.OpenItem(DeskItemSheetTarget(checklistId, fillId, item.id))
}

private fun DeskCaptureKind.toInputKind(): AnalyzeInputKind = when (this) {
    DeskCaptureKind.Photo -> AnalyzeInputKind.PHOTO
    DeskCaptureKind.Pdf -> AnalyzeInputKind.PDF
    DeskCaptureKind.Link -> AnalyzeInputKind.WEB_LINK
}

/**
 * UI_SKELETON (compose-expert polishes): "Choose a list" for a per-list tile. Plain rows; an empty
 * account gets "No projects yet" + "New project" instead of an empty sheet.
 */
@Composable
private fun DeskListPickerSheet(
    picker: DeskListPicker,
    onPick: (Long) -> Unit,
    onNewProject: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheetOrDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(Res.string.desk_gallery_choose_list), style = MaterialTheme.typography.titleLarge) },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingLg),
        ) {
            if (picker.choices.isEmpty()) {
                Text(
                    stringResource(Res.string.desk_projects_empty_title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
                )
                AppButton(
                    text = stringResource(Res.string.desk_projects_new),
                    onClick = onNewProject,
                    modifier = Modifier.padding(horizontal = AppDimens.SpacingLg),
                )
            }
            picker.choices.forEach { choice ->
                Text(
                    choice.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { onPick(choice.checklistId) }
                        .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
                )
            }
        }
    }
}

/** UI_SKELETON (compose-expert polishes): Home settings — the Morning brief switch. */
@Composable
private fun DeskHomeSettingsSheet(briefEnabled: Boolean, onBriefChange: (Boolean) -> Unit, onDismiss: () -> Unit) {
    AdaptiveSheetOrDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(Res.string.desk_overflow_settings), style = MaterialTheme.typography.titleLarge) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Switch) { onBriefChange(!briefEnabled) }
                .padding(horizontal = AppDimens.SpacingLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(Res.string.desk_edit_section_brief), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            AppSwitch(checked = briefEnabled, onCheckedChange = null)
        }
        Box(Modifier.padding(bottom = AppDimens.SpacingLg))
    }
}

private const val PAYWALL_SOURCE_DESK_EXAMPLE = "desk_example"
