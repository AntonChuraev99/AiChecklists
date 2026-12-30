package com.antonchuraev.homesearchchecklist

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavEvent
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.LocalLateReminderSettings
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateWeeklyChecklistUseCase
import com.antonchuraev.homesearchchecklist.deeplink.GalleryLists
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.deeplink.handleGalleryDeepLink
import com.antonchuraev.homesearchchecklist.deeplink.openListsFromGalleryLinks
import com.antonchuraev.homesearchchecklist.deeplink.openPaywallsFromGalleryLinks
import com.antonchuraev.homesearchchecklist.core.common.api.onboardingCompletedByLink
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.LocalReminderAskShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAskHost
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import com.antonchuraev.homesearchchecklist.csat.CsatBottomSheet
import com.antonchuraev.homesearchchecklist.csat.CsatIntent
import com.antonchuraev.homesearchchecklist.csat.CsatViewModel
import com.antonchuraev.homesearchchecklist.csat.InAppReviewLauncher
import com.antonchuraev.homesearchchecklist.aichat.ReminderPermissionHost
import com.antonchuraev.homesearchchecklist.appupdate.AppUpdateLauncher
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguageSync
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.ThemeRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.navigation.onboardingPathSlots
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppModalBottomSheet
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppLocaleEnvironment
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.customAppLocale
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.feature.updatefeed.presentation.components.WidgetInstructionOverlay
import com.antonchuraev.homesearchchecklist.navigation.AdaptiveNavigationShell
import com.antonchuraev.homesearchchecklist.navigation.DrawerDestination
import com.antonchuraev.homesearchchecklist.navigation.EmptyDetailPlaceholder
// ── v2 navigation A/B arm ────────────────────────────────────────────────────────────────────
// Everything the v2 arm needs is imported here and gated inside this file only. Keeping ALL the
// arm branching in App.kt is deliberate: a reviewer can prove the control arm is untouched by
// reading one diff, which a CompositionLocal (an invisible second channel readable from any
// shared composable) would make impossible.
import com.antonchuraev.homesearchchecklist.core.common.api.NavExperimentResolver
import com.antonchuraev.homesearchchecklist.core.common.api.NavVariant
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.AskGistiRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxRoute
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeViewHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeTabRoute
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeLaunchSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSyncEventRelay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsRoute
import com.antonchuraev.homesearchchecklist.navigation.OverviewScreen
import com.antonchuraev.homesearchchecklist.navigation.SettingsEntry
import com.antonchuraev.homesearchchecklist.navigation.V2ChatDockOverlay
import com.antonchuraev.homesearchchecklist.navigation.chatDockKeepExpanded
import com.antonchuraev.homesearchchecklist.navigation.rememberShellHostedNav
import com.antonchuraev.homesearchchecklist.navigation.showCalendarTab
import com.antonchuraev.homesearchchecklist.navigation.trimToInboxRoot
import com.antonchuraev.homesearchchecklist.navigation.V2Destination
import com.antonchuraev.homesearchchecklist.navigation.V2NavigationShell
import com.antonchuraev.homesearchchecklist.navigation.V2ShellMetrics
import com.antonchuraev.homesearchchecklist.gestures.ApplyEdgeSwipeExclusion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalysisReadySnackbarEffect
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AppRootSnackbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.weekly_checklist_default_name
import aichecklists.core.designsystem.generated.resources.gallery_deeplink_not_found
import aichecklists.core.designsystem.generated.resources.gallery_deeplink_error
import aichecklists.core.designsystem.generated.resources.feedback_thanks_message
import aichecklists.core.designsystem.generated.resources.chat_dock_ask_about
import aichecklists.core.designsystem.generated.resources.chat_dock_context_inbox
import aichecklists.core.designsystem.generated.resources.chat_dock_context_overview
import aichecklists.core.designsystem.generated.resources.chat_dock_context_projects
import aichecklists.core.designsystem.generated.resources.chat_dock_context_today
import aichecklists.core.designsystem.generated.resources.chat_dispatch_move_blocked
import aichecklists.core.designsystem.generated.resources.chat_dispatch_move_same_list
import aichecklists.core.designsystem.generated.resources.chat_dispatch_moved_item
import aichecklists.core.designsystem.generated.resources.chat_prompt_triage_inbox_query
import aichecklists.core.designsystem.generated.resources.chat_ambiguous_match
import aichecklists.core.designsystem.generated.resources.chat_apply_error
import aichecklists.core.designsystem.generated.resources.chat_dispatch_added
import aichecklists.core.designsystem.generated.resources.chat_dispatch_added_to
import aichecklists.core.designsystem.generated.resources.chat_dispatch_added_many_to
import aichecklists.core.designsystem.generated.resources.chat_dispatch_add_empty
import aichecklists.core.designsystem.generated.resources.chat_dispatch_renamed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_already_done
import aichecklists.core.designsystem.generated.resources.chat_dispatch_completed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_completed_items_removed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_created_empty
import aichecklists.core.designsystem.generated.resources.chat_dispatch_created_from_attachment
import aichecklists.core.designsystem.generated.resources.chat_dispatch_created_with_many
import aichecklists.core.designsystem.generated.resources.chat_dispatch_created_with_one
import aichecklists.core.designsystem.generated.resources.chat_dispatch_deleted
import aichecklists.core.designsystem.generated.resources.chat_dispatch_fill_load_failed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_find_blank
import aichecklists.core.designsystem.generated.resources.chat_dispatch_find_no_match
import aichecklists.core.designsystem.generated.resources.chat_dispatch_find_success
import aichecklists.core.designsystem.generated.resources.chat_dispatch_item_not_found
import aichecklists.core.designsystem.generated.resources.chat_dispatch_moved_many
import aichecklists.core.designsystem.generated.resources.chat_dispatch_moved_one
import aichecklists.core.designsystem.generated.resources.chat_dispatch_no_checklist_match
import aichecklists.core.designsystem.generated.resources.chat_dispatch_no_checklists
import aichecklists.core.designsystem.generated.resources.chat_dispatch_no_completed_items
import aichecklists.core.designsystem.generated.resources.chat_dispatch_no_reminders_on_day
import aichecklists.core.designsystem.generated.resources.chat_dispatch_operation_failed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_reminder_set
import aichecklists.core.designsystem.generated.resources.chat_extract_fail
import aichecklists.core.designsystem.generated.resources.chat_feedback_blank_hint
import aichecklists.core.designsystem.generated.resources.chat_feedback_submitted
import aichecklists.core.designsystem.generated.resources.chat_generic_error
import aichecklists.core.designsystem.generated.resources.chat_history_load_error
import aichecklists.core.designsystem.generated.resources.chat_completion_error
import aichecklists.core.designsystem.generated.resources.chat_error_offline
import aichecklists.core.designsystem.generated.resources.chat_error_message_too_long
import aichecklists.core.designsystem.generated.resources.chat_error_service
import aichecklists.core.designsystem.generated.resources.chat_error_timeout
import aichecklists.core.designsystem.generated.resources.chat_mic_hold_to_record
import aichecklists.core.designsystem.generated.resources.chat_mic_permission_denied
import aichecklists.core.designsystem.generated.resources.chat_recording_failed
import aichecklists.core.designsystem.generated.resources.chat_not_found
import aichecklists.core.designsystem.generated.resources.chat_recording_cancelled
import aichecklists.core.designsystem.generated.resources.chat_requires_premium
import aichecklists.core.designsystem.generated.resources.chat_thumb_up_thanks
import aichecklists.core.designsystem.generated.resources.chat_transcribe_empty
import aichecklists.core.designsystem.generated.resources.sign_in_unavailable
import aichecklists.core.designsystem.generated.resources.chat_transcribe_error
import aichecklists.core.designsystem.generated.resources.chat_transcribing
import aichecklists.core.designsystem.generated.resources.chat_unknown_intent_hint
import aichecklists.core.designsystem.generated.resources.chat_voice_too_short
import aichecklists.core.designsystem.generated.resources.chat_preview_cancelled_message
import aichecklists.core.designsystem.generated.resources.chat_agent_round_limit
import aichecklists.core.designsystem.generated.resources.chat_move_no_other_lists
import aichecklists.core.designsystem.generated.resources.chat_attach_analyze_empty
import aichecklists.core.designsystem.generated.resources.chat_attach_analyze_failed
import aichecklists.core.designsystem.generated.resources.chat_attach_limit_reached
import aichecklists.core.designsystem.generated.resources.chat_attach_no_files
import aichecklists.core.designsystem.generated.resources.chat_attach_store_failed
import aichecklists.core.designsystem.generated.resources.chat_attach_unsupported_type
import aichecklists.core.designsystem.generated.resources.chat_choice_dismissed_message
import aichecklists.core.designsystem.generated.resources.chat_choice_edit_empty_hint
import aichecklists.core.designsystem.generated.resources.empty_ask_gisti_query
import aichecklists.core.designsystem.generated.resources.chat_dispatch_attached_many
import aichecklists.core.designsystem.generated.resources.chat_dispatch_attached_one
import aichecklists.core.designsystem.generated.resources.chat_result_moved_to
import aichecklists.core.designsystem.generated.resources.chat_result_remembered_list
import aichecklists.core.designsystem.generated.resources.chat_result_undone_add
import aichecklists.core.designsystem.generated.resources.chat_result_undone_complete
import aichecklists.core.designsystem.generated.resources.chat_undo_item_gone
import aichecklists.core.designsystem.generated.resources.chat_panel_greeting
import aichecklists.core.designsystem.generated.resources.main_create_with_ai_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_link_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_remind_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_plan_day_query
import aichecklists.core.designsystem.generated.resources.checklist_prompt_whats_missing_query
import aichecklists.core.designsystem.generated.resources.checklist_prompt_generate_ideas_query
import aichecklists.core.designsystem.generated.resources.checklist_prompt_summary_query
import aichecklists.core.designsystem.generated.resources.checklist_prompt_add_items_query
import aichecklists.core.designsystem.generated.resources.checklist_prompt_remind_prefill
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiQuickAction
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiChecklistAction
import org.jetbrains.compose.resources.stringResource
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistScreen
import com.antonchuraev.homesearchchecklist.feature.create.presentation.preview.TemplatePreviewScreen
import com.antonchuraev.homesearchchecklist.feature.create.presentation.templates.TemplatesScreen
import com.antonchuraev.homesearchchecklist.feature.debug.presentation.DebugScreen
import com.antonchuraev.homesearchchecklist.feature.debug.presentation.OnboardingsScreen
import com.antonchuraev.homesearchchecklist.feature.debug.presentation.ScreenCatalogScreen
import com.antonchuraev.homesearchchecklist.feature.debug.presentation.StoreScreenshotScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.MainScreen
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatRoute
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatScreenIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatScreenSideEffect
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatViewModel
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.VoicePressTerminalGate
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.endVoicePress
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.VoiceEntryDecision
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.shouldCancelVoiceOnBackground
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.shouldCancelVoiceWhenDockGone
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.voiceEntryDecision
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.logVoiceRecorderError
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AiChatFeaturesHelpSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AiChoiceResponse
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AttachedChoiceActions
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatFeedbackSheet
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatInputRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatBody
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatContent
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatStartActions
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatInfoSheets
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatEmptyState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeader
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeaderNavigation
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatMessageBubble
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatTypingIndicator
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatRecordingOverlay
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatSurface
import androidx.compose.foundation.gestures.AnchoredDraggableState
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatDockItemCreateOverride
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.DockAnchor
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.DockFullExpandState
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiExpandableDockContent
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiFullChatOverlay
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.gistiDockColor
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatAttachmentSourceSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatAttachmentChipStrip
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBanner
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerDefaults
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ctaIntent
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerType
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.rememberFilePickerLauncher
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.rememberAudioRecorderLauncher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarRoute
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayRoute
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WelcomeOnboardingScreen
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeScreen
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeResultPreviewScreen
import com.antonchuraev.homesearchchecklist.feature.splash.presentation.SplashScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fill.FillDetailScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fills.FillsListScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.picker.AddToChecklistPickerScreen
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.PaywallRoute
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.SubscriptionStatusScreen
import com.antonchuraev.homesearchchecklist.feature.sharing.presentation.ShareScreen
import com.antonchuraev.homesearchchecklist.feature.updatefeed.presentation.UpdateFeedScreen
import com.antonchuraev.homesearchchecklist.mcp.McpScreen
import com.antonchuraev.homesearchchecklist.telegram.PendingTelegramLink
import com.antonchuraev.homesearchchecklist.telegram.ReminderProfileSync
import com.antonchuraev.homesearchchecklist.telegram.TelegramLinkRepository
import com.antonchuraev.homesearchchecklist.telegram.TelegramRoute
import com.antonchuraev.homesearchchecklist.telegram.handleTelegramLinkClaim
import com.antonchuraev.homesearchchecklist.telegram.resolveTelegramSnackbar
import com.antonchuraev.homesearchchecklist.telegram.telegramAuthPhaseFlow
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.LocalReminderDeliveryHost
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDeliveryChannelController
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDeliveryHost
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.activation.ActivationReminderHost
import com.antonchuraev.homesearchchecklist.activation.ReminderTargetSaver
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.antonchuraev.homesearchchecklist.activation.WidgetPromoSheet
import com.antonchuraev.homesearchchecklist.feature.onboarding.isWidgetSupported
import kotlinx.datetime.plus
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunchRequests
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceCapabilities
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.VoiceCallAction
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.VoiceCallRoute
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.VoiceCallUiState
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.VoiceCallViewModel
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.formatCallClock
import aichecklists.core.designsystem.generated.resources.voice_call_snackbar_call_ended
import org.jetbrains.compose.resources.getString
import org.koin.core.qualifier.named
import org.koin.compose.KoinContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import org.koin.compose.koinInject
import com.antonchuraev.homesearchchecklist.navigation.handOverToChat
import aichecklists.core.designsystem.generated.resources.desk_msg_pinned
import aichecklists.core.designsystem.generated.resources.onboarding_signed_in_lists
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext

/**
 * Substitutes `%1$s`, `%2$s`, … placeholders with the given args (positional).
 * Local copy of `applyFormatArgs` from ChatRoute (which is `internal` to feature/aichat/impl).
 * Must be kept in sync with the canonical version.
 */
private fun applyFormatArgsLocal(template: String, args: List<String>): String {
    if (args.isEmpty()) return template
    var result = template
    args.forEachIndexed { index, arg ->
        val placeholder = "%${index + 1}\$s"
        result = result.replace(placeholder, arg)
    }
    return result
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
@Preview
fun App() {
    // Koin is started globally in GistiApplication.onCreate().
    // We hold a remembered reference to the already-started Koin so that
    // NavDisplay recompositions never lose the scope — `remember` keeps the same instance
    // across recompositions without ever calling stopKoin. This pattern fixes Crashlytics
    // issue edf060726547384d4e61afa21b1529ea (Koin #2240, marked wontfix).
    val koin = remember { GlobalContext.get() }
    KoinContext(koin) {
        val logger: AppLogger = remember { koin.get<AppLogger>() }
        LaunchedEffect(Unit) {
            logger.debug("App", "App composable start, Koin ref stable")
        }

        // Nav3: AppNavigator owns the NavBackStack (SnapshotStateList<NavKey>).
        // No NavController, no async Channel — mutations are synchronous.
        // Splash is seeded inside AppNavigatorImpl.init {} (DI-time, BEFORE first
        // composition). A LaunchedEffect-based seed would run after composition
        // and crash NavDisplay with "backstack cannot be empty".
        val navigator: AppNavigator = remember { koin.get<AppNavigator>() }

        val themeRepository: ThemeRepository = remember { koin.get<ThemeRepository>() }
        val themeMode by themeRepository.themeMode.collectAsStateWithLifecycle(initialValue = AppThemeMode.Light)
        val dynamicColor by themeRepository.dynamicColor.collectAsStateWithLifecycle(initialValue = false)
        val systemDark = isSystemInDarkTheme()
        val darkTheme = when (themeMode) {
            AppThemeMode.Light -> false
            AppThemeMode.Dark -> true
            AppThemeMode.System -> systemDark
        }

        val languageRepository: LanguageRepository = remember { koin.get<LanguageRepository>() }
        val languageSync: AppLanguageSync = remember { koin.get<AppLanguageSync>() }
        // Collect the language DIRECTLY — do NOT use collectAsStateWithLifecycle(initialValue = …).
        // An initialValue placeholder caused an infinite Activity-recreate loop on Android 33+:
        // each (re)composition first sees the placeholder (System → empty LocaleList) and only then
        // the real value (e.g. English → [en]). Because syncWithSystem() → setApplicationLocales()
        // RECREATES the Activity, the placeholder and the real value kept flipping the system locale
        // [] ↔ [en], each flip triggering another recreate → it never settled. A raw Flow collect
        // emits the real value first — the person's latest choice, made here or in the system settings —
        // and syncWithSystem writes to the system only a choice made HERE, so it converges after at most one
        // recreate; distinctUntilChanged drops duplicate emissions within a session.
        LaunchedEffect(Unit) {
            languageRepository.language.distinctUntilChanged().collect { lang ->
                // Android 33+: the system per-app language follows a choice made in the app, and the other way
                // round (no-op elsewhere). First: what "System" means below is read from the system.
                runCatching { languageSync.syncWithSystem() }.onFailure { e ->
                    if (e is CancellationException) throw e
                    logger.error("Language", "syncing the app language with the system failed: ${e.message}", e)
                }
                customAppLocale = lang.tag    // drives Compose string resources immediately (all platforms)
            }
        }
        // Two complementary layers protect the chosen language against the Google Play
        // Billing sheet resetting the process-global Locale.getDefault():
        //  • Android 33+ — syncWithSystem() hands the locale to the OS, which keeps our
        //    process locale correct across the whole billing round-trip → no flash at all.
        //  • Android <33 — no system per-app-locale API, so MainActivity.onResume re-asserts
        //    synchronously before the next frame. That kills the "stuck in device language
        //    until restart" bug, but a residual one-frame flash on sheet close remains
        //    (accepted, deferred: docs/todos/2026-06-15-locale-flash-on-billing-cmp-limitation.md).

        val googleAuthRepository: GoogleAuthRepository = remember { koin.get<GoogleAuthRepository>() }
        val userDataRepository: UserDataRepository = remember { koin.get<UserDataRepository>() }
        // [AuthDiag] TEMP — remove after web Google-login fix is verified
        val authDiagLogger: AppLogger = remember { koin.get<AppLogger>() }
        val userData by userDataRepository.getUserDataFlow()
            .collectAsStateWithLifecycle(initialValue = UserData())
        val googleAuthState by googleAuthRepository.authState
            .collectAsStateWithLifecycle(initialValue = GoogleAuthState.NotAuthenticated)

        // [AuthDiag] TEMP — exposes whether the Firebase auth state and the
        // DataStore-backed userData.isGoogleLinked (what the drawer reads) are in
        // sync. If firebaseAuthState=Authenticated but isGoogleLinked=false, the
        // drawer shows "Sign in" despite being logged in. Remove after fix.
        LaunchedEffect(googleAuthState, userData.isGoogleLinked, userData.googleEmail) {
            authDiagLogger.debug(
                "AuthDiag",
                "STATE firebaseAuthState=" + googleAuthState::class.simpleName +
                    " | userData.isGoogleLinked=" + userData.isGoogleLinked +
                    " | userData.googleEmail=" + (userData.googleEmail ?: "null"),
            )
        }

        val scope = rememberCoroutineScope()

        // Sign-in failures used to be logged and nothing else: the user tapped "Sign in", Firebase
        // signed them in, linkGoogleAccount failed, and the drawer just kept saying "Sign in" with
        // no explanation (Crashlytics fa36c2ee). snackbarHostState is declared further down the
        // tree, so the failure is relayed through this flow instead of restructuring the layout.
        val signInFailed = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

        // Sign-in → account link and sign-out are the shared session rules (SessionCoordinator, ADR
        // 2026-11-18 step 3.2c); this composable keeps only the snackbar. The drawer / chat / Telegram
        // path has never emitted the login funnel events — kept that way (trackFunnel = false).
        val sessionCoordinator: SessionCoordinator = koinInject()
        val handleSignIn: () -> Unit = {
            scope.launch {
                authDiagLogger.debug("AuthDiag", "handleSignIn: click -> SessionCoordinator.signInWithGoogle()")
                when (val outcome = sessionCoordinator.signInWithGoogle(trackFunnel = false)) {
                    is SignInOutcome.Success -> authDiagLogger.debug(
                        "AuthDiag",
                        "handleSignIn: linkGoogleAccount SUCCESS email=" + outcome.link.googleEmail +
                            " -> isGoogleLinked should now be true",
                    )
                    // Every failure (sign-in, missing token, link) is logged by the coordinator.
                    is SignInOutcome.Failure -> signInFailed.tryEmit(Unit)
                }
            }
        }

        val handleSignOut: () -> Unit = {
            scope.launch { sessionCoordinator.signOut() }
        }

        val csatViewModel: CsatViewModel = koinInject()
        val csatState by csatViewModel.screenState.collectAsState()

        // Live AI-credits / premium sync: Firestore listener on users/{userId} keeps the
        // cached balance current and shared across web/Android (credits are spent server-side).
        // Started once per process: start() is latched inside the coordinator.
        LaunchedEffect(Unit) { sessionCoordinator.start() }

        // Home Deck layout sync (FEATURE_SPEC §5.4) starts with the APP: a sign-in from Settings must
        // reconcile the desk even if it was never opened, and its RestoredFromAccount Undo is held by
        // the relay until the desk shows it. Android only (owner decision 13: no desk on the web).
        if (isWidgetSupported()) {
            val deskSync: DeskSyncEventRelay = koinInject()
            LaunchedEffect(deskSync) { deskSync.start() }
        }

        // Telegram reminders (phase 4): device zone → users/{google_uid} and the reminder-channel
        // cache ReminderReceiver reads; re-checked on every foreground (ON_START below).
        val reminderProfileSync: ReminderProfileSync = koinInject()
        LaunchedEffect(Unit) { reminderProfileSync.start() }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { reminderProfileSync.onForeground() }

        var showWidgetInstruction by remember { mutableStateOf(false) }
        val createWeeklyChecklistUseCase: CreateWeeklyChecklistUseCase = koinInject()
        val weeklyActivationCoordinator: ActivationCoordinator = koinInject()
        val weeklyDefaultName = stringResource(Res.string.weekly_checklist_default_name)
        LaunchedEffect(Unit) {
            navigator.events.collect { event ->
                when (event) {
                    AppNavEvent.ShowWidgetInstruction -> {
                        if (!showWidgetInstruction) {
                            showWidgetInstruction = true
                        }
                    }
                    AppNavEvent.CreateWeeklyChecklistRequested -> {
                        when (val result = createWeeklyChecklistUseCase(weeklyDefaultName)) {
                            is CreateWeeklyChecklistUseCase.Result.Created -> {
                                // The user's own list (Update Feed "My Week" CTA) — same funnel hook
                                // as TemplatesViewModel's weekly path.
                                weeklyActivationCoordinator.onUserChecklistCreated(result.checklistId)
                                navigator.navigateToChecklistDetail(result.checklistId, clearBackStack = true)
                            }
                            CreateWeeklyChecklistUseCase.Result.RequiresUpgrade ->
                                navigator.navigateToPaywall(source = "weekly_mode_limit")
                        }
                    }
                }
            }
        }

        AppTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
            AppLocaleEnvironment {
            val snackbarHostState = remember { SnackbarHostState() }
            // Created here, before onboarding can end: that is how it knows the first launch.
            val exactAlarmAsk: ExactAlarmAsk = koinInject()
            val fullScreenAsk: FullScreenAsk = koinInject()
            val feedbackThanksMessage = stringResource(Res.string.feedback_thanks_message)
            LaunchedEffect(csatState.showFeedbackThanks) {
                if (csatState.showFeedbackThanks) {
                    snackbarHostState.showSnackbar(feedbackThanksMessage)
                    csatViewModel.sendIntent(CsatIntent.FeedbackThanksShown)
                }
            }

            // Google sign-in from the drawer: every failure branch above emits here, so a tap can
            // no longer end in silence. Without this the account silently stayed unlinked and the
            // drawer kept offering "Sign in" — indistinguishable, to the user, from a dead button.
            val signInUnavailableMessage = stringResource(Res.string.sign_in_unavailable)
            LaunchedEffect(Unit) {
                signInFailed.collect { snackbarHostState.showSnackbar(signInUnavailableMessage) }
            }

            // Background AI analyses that finished while no Analyze screen watched them: one app
            // snackbar "ready · Open" (never an automatic navigation), plus resumePending() once at
            // start so jobs interrupted by process death / a web reload run again.
            AnalysisReadySnackbarEffect(snackbarHostState = snackbarHostState, navigator = navigator)

            // ── Gallery deep-link (app.gisti-ai.com/?g=create&template={slug}) ─────────
            // The platform entry point (Android MainActivity) parses the link and
            // push it into PendingGalleryDeepLink; we observe it here and hand each arrival to
            // handleGalleryDeepLink, which owns the funnel + create + consumption. The body lives
            // in deeplink/GalleryDeepLinkHandler.kt so its cancellation behaviour is unit-testable
            // (a LaunchedEffect body is not) — see GalleryDeepLinkFunnelTest.
            val pendingGalleryDeepLink: PendingGalleryDeepLink = koinInject()
            val createFromGalleryUseCase: CreateChecklistFromGalleryTemplateUseCase = koinInject()
            val galleryLists: GalleryLists = koinInject()
            val analyticsTracker: AnalyticsTracker = koinInject()
            val completeOnboardingUseCase: CompleteOnboardingUseCase = koinInject()
            val galleryNotFoundMessage = stringResource(Res.string.gallery_deeplink_not_found)
            val galleryErrorMessage = stringResource(Res.string.gallery_deeplink_error)
            // Every Activity instance collects these holders, the stopped ones too: an arrival waits for a
            // visible one, and ArrivalGate gives it to one of them.
            val arrivalLifecycle = LocalLifecycleOwner.current.lifecycle
            val awaitVisible: suspend () -> Unit = {
                arrivalLifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
            }
            LaunchedEffect(Unit) {
                pendingGalleryDeepLink.handleEach(awaitVisible) { link ->
                    handleGalleryDeepLink(
                        link = link,
                        pending = pendingGalleryDeepLink,
                        analyticsTracker = analyticsTracker,
                        createFromGallery = { slug ->
                            createFromGalleryUseCase(slug) { checklistId ->
                                persisted(checklistId)
                                galleryLists.remember(slug, checklistId)
                            }
                        },
                        findExisting = galleryLists::find,
                        isLimitReached = galleryLists::isFreeLimitReached,
                        onLimitReached = pendingGalleryDeepLink::offerPaywall,
                        // Only recorded: the splash still replaces the stack after this.
                        onCreated = pendingGalleryDeepLink::offerList,
                        // Not awaited: the splash waits for the link to be consumed, not for a snackbar.
                        showNotFoundMessage = { launch { snackbarHostState.showSnackbar(galleryNotFoundMessage) } },
                        showErrorMessage = { launch { snackbarHostState.showSnackbar(galleryErrorMessage) } },
                    )
                }
            }
            LaunchedEffect(Unit) {
                openListsFromGalleryLinks(
                    pending = pendingGalleryDeepLink,
                    awaitScreen = {
                        awaitVisible()
                        navigator.awaitShellOrOnboarding()
                    },
                    leaveOnboarding = {
                        navigator.leaveOnboarding(
                            report = analyticsTracker::onboardingCompletedByLink,
                            complete = { completeOnboardingUseCase() },
                            logger = logger,
                        )
                    },
                    openList = { navigator.navigateToChecklistDetail(it, clearBackStack = true) },
                )
            }
            LaunchedEffect(Unit) {
                openPaywallsFromGalleryLinks(
                    pending = pendingGalleryDeepLink,
                    awaitScreen = {
                        awaitVisible()
                        navigator.awaitShellOrOnboarding()
                    },
                    openPaywall = {
                        // A second tap on a link over the open paywall must not stack another one.
                        if (navigator.backStack.lastOrNull() !is AppNavRoute.Paywall) {
                            navigator.navigateToPaywall(source = "gallery_link_limit")
                        }
                    },
                )
            }

            // ── Telegram screen + bot sign-in link (app.gisti-ai.com/?tg_link=<token>) ──────
            // Pushed as a detail screen like MCP, with the same top-of-stack dedupe (in the navigator).
            // `source` goes out with telegram_screen_opened (spec §6).
            val openTelegramScreen: (source: String) -> Unit = { source ->
                navigator.navigateToTelegram(source)
            }
            // Reminder sheet "Where all reminders go" row (spec §5.2): one app-scoped controller for
            // every sheet. Connect pushes the Telegram screen; the sheet's host entry leaves
            // composition (NavDisplay draws only the top scene, and the Telegram entry has no pane
            // metadata, so even two-pane Expanded collapses to it), which disposes the
            // ModalBottomSheet window. The open sheet + pending Repeat config live in the host VM,
            // so Back re-shows the same sheet with the new link state.
            val reminderDeliveryController: ReminderDeliveryChannelController = koinInject()
            val reminderDeliveryHost = remember(reminderDeliveryController) {
                ReminderDeliveryHost(
                    controller = reminderDeliveryController,
                    openTelegram = {
                        navigator.navigateToTelegram(AnalyticsEvents.Telegram.SCREEN_SOURCE_REMINDER_SHEET)
                    },
                )
            }
            // The platform entry point (Android MainActivity) pushes the token into
            // PendingTelegramLink; handleTelegramLinkClaim waits for Google sign-in, claims it and
            // answers with an app-level snackbar (spec §4.7) — the body lives in
            // telegram/TelegramLinkClaimHandler.kt so it is unit-testable.
            val pendingTelegramLink: PendingTelegramLink = koinInject()
            val telegramLinkRepository: TelegramLinkRepository = koinInject()
            LaunchedEffect(Unit) {
                val telegramAuthPhase = telegramAuthPhaseFlow(googleAuthRepository, userDataRepository)
                pendingTelegramLink.handleEach(awaitVisible) { token ->
                    handleTelegramLinkClaim(
                        token = token,
                        pending = pendingTelegramLink,
                        authPhase = telegramAuthPhase,
                        repository = telegramLinkRepository,
                        analyticsTracker = analyticsTracker,
                        // Cold start: the stack is [Splash] / [WelcomeOnboarding]; both end in a
                        // replaceStack that would wipe a Telegram route pushed earlier. Wait for a
                        // shell root (Main / Inbox / any v2 tab) — the same set the navigator treats
                        // as the stack's root.
                        awaitAppShell = navigator::awaitAppShell,
                        openTelegramScreen = {
                            openTelegramScreen(AnalyticsEvents.Telegram.SCREEN_SOURCE_DEEP_LINK)
                        },
                        // Not awaited: the next token must not wait for this snackbar to go.
                        showSnackbar = { message ->
                            launch {
                                val withDuration = resolveTelegramSnackbar(message)
                                snackbarHostState.showSnackbar(
                                    message = withDuration.text,
                                    duration = withDuration.duration,
                                )
                            }
                        },
                    )
                }
            }

            // ── App-level Inline Chat Panel ────────────────────────────────────────
            // One shared inline panel hosted at the root Box level so both MainScreen
            // and ChecklistDetailScreen can open it without importing feature/aichat.
            // Each caller provides only `onOpenInlineChat(checklistId?, label?)` —
            // no aichat import required.
            //
            // Route-gating: panel is collapsed automatically on ANY top-route change, so
            // an open dock never travels across navigation (e.g. into ChecklistDetail).
            // chatSheetOpen is now a WRITE-ONLY MIRROR of the per-screen dock's drag state: the screen
            // owns the AnchoredDraggableState and reports expand/collapse up via onChatExpandedChanged,
            // which flips this. App reads it only for analytics + context-seed + the banner label. The
            // screens never read it back (one-way), so there is no drag↔state feedback loop.
            var chatSheetOpen by rememberSaveable { mutableStateOf(false) }
            var chatSheetContextId by rememberSaveable { mutableStateOf<Long?>(null) }
            var chatSheetContextLabel by rememberSaveable { mutableStateOf<String?>(null) }
            // Bumped on every top-route change → each screen animates its dock back to Peek.
            var routeCollapseSignal by remember { mutableStateOf(0) }

            // Collapse the chat dock on ANY top-route change so an open dock never
            // "travels" with navigation — e.g. opening a checklist from Main must close
            // the input sheet instead of leaving it floating over the detail screen.
            // The dock re-opens only via an explicit AskGisti / chip tap on the new screen.
            // (A dock opened in place does NOT re-trigger this: backStack.last is unchanged,
            // so currentTopRoute is stable and the effect does not re-run.)
            //
            // PERF: every back-stack value this body needs is a `derivedStateOf` delegate, read ONLY
            // inside a [ReadScope] / lambda — never in this body. A direct read here subscribed the
            // whole App root to the SnapshotStateList, so each tab switch re-ran the shell, the file
            // pickers, renderNav and the entryProvider (Perfetto composition trace, 2026-12-11).
            val currentTopRoute by remember(navigator) {
                derivedStateOf { navigator.backStack.lastOrNull() }
            }
            ReadScope {
                LaunchedEffect(currentTopRoute) {
                    // Tell the mounted screens to collapse their dock to Peek, and clear the mirror.
                    routeCollapseSignal++
                    if (chatSheetOpen) {
                        chatSheetOpen = false
                    }
                }
            }

            // ── Navigation A/B arm (nav_v2_arm) ──────────────────────────────────────────────
            // The arm is held in ONE state holder owned by this composable — deliberately not a
            // CompositionLocal. Every v2 branch below therefore reads `navVariant` by name, so the
            // full set of gated call sites is greppable in this file and nothing outside it can
            // silently read the arm inside code the CONTROL arm also executes.
            //
            // currentArm() is non-suspending and returns CONTROL until the resolver has an answer,
            // so the very first frame always renders the safe arm.
            val navResolver: NavExperimentResolver = koinInject()
            var navVariant by remember { mutableStateOf(navResolver.currentArm()) }
            // LATCHED once a shell is mounted (set in the nav_shell_shown effect below).
            //
            // SplashViewModel awaits ensureResolved() before it navigates, so by the time a tab
            // route exists the arm is already in the resolver's per-process cache and the effect
            // below merely adopts it without suspending. The latch covers the paths that bypass
            // Splash's await (a deep link landing straight on a tab, a process restart into a saved
            // stack): without it a late-arriving arm would flip navVariant under a LIVE screen,
            // which swaps AdaptiveNavigationShell for V2NavigationShell in the `when` far below —
            // replacing the whole navigation chrome under the user — and then re-roots the back stack
            // at Inbox mid-task.
            //
            // Once latched the resolver is no longer polled, which also stops the unbounded
            // DataStore + Remote Config round-trip that an unassigned arm would otherwise repeat on
            // every single top-route change, for the life of the install, in the CONTROL arm.
            var armLatched by remember { mutableStateOf(false) }
            // True once ensureResolved() has returned at least once in this process — NOT the same as
            // "an arm was assigned". It gates the shell mount below so no shell is built on the
            // pre-resolution CONTROL seed and then swapped. Seeded from the resolver's own cache, so a
            // launch that already resolved during Splash renders its shell on the very first frame.
            var armResolved by remember { mutableStateOf(navResolver.isArmAssigned()) }
            ReadScope {
                LaunchedEffect(currentTopRoute) {
                    if (!armLatched) {
                        navVariant = navResolver.ensureResolved()
                        armResolved = true
                    }
                }
            }

            // Callback passed down to home screens — no aichat import needed.
            // For MainScreen: called with (null, null) — no checklist context.
            // For ChecklistDetailScreen: called with (checklistId, checklistName).
            val onOpenChatSheet: (Long?, String?) -> Unit = { checklistId, checklistName ->
                chatSheetContextId = checklistId
                chatSheetContextLabel = checklistName
                chatSheetOpen = true
            }

            // ChatViewModel singleton for the sheet (same ViewModel survives sheet hide/show,
            // keeping message history intact as required by the spec).
            val chatViewModel: ChatViewModel = koinViewModel()
            // PERF: the State object is kept so composition at THIS level reads only narrow derived
            // fields (below). `chatUiState` itself may be read freely inside event lambdas, effect
            // bodies and child composable lambdas (their own scopes) — but a direct read in this
            // body would recompose the whole App, incl. NavDisplay, on every keystroke in the dock.
            val chatUiStateHolder = chatViewModel.screenState.collectAsStateWithLifecycle()
            val chatUiState by chatUiStateHolder
            val chatIsRecording by remember { derivedStateOf { chatUiStateHolder.value.isRecording } }
            val chatAttachmentPickerType by remember {
                derivedStateOf { chatUiStateHolder.value.attachmentPickerType }
            }
            val chatInputBlankState = remember { derivedStateOf { chatUiStateHolder.value.inputText.isBlank() } }
            val chatFeedbackTarget by remember { derivedStateOf { chatUiStateHolder.value.feedbackTarget } }

            // WHERE the dock is anchored — derived, never stored (see [chatSurfaceFor]). `Unknown` in
            // the control arm makes every screen-aware branch below inert there.
            // derivedStateOf (PERF note at currentTopRoute): navVariant and chatSheetContextId are read
            // inside the derivation, so it re-evaluates on all three inputs without keying remember.
            val chatSurface by remember(navigator) {
                derivedStateOf { chatSurfaceFor(navigator.backStack.toList(), navVariant, chatSheetContextId) }
            }

            // When the panel opens, seed the screen context so Layer 1/2/3 requests default to the
            // right checklist AND know which screen they were asked from. Also re-seeds when the
            // context changes without the panel closing (e.g. the user taps another checklist's
            // dock while the panel is open, or the tab under an open dock changes).
            //
            // Declared ABOVE the ai_chat_opened effect on purpose: LaunchedEffects run in
            // composition order, and `ai_chat_opened` reads `contextSurface` off the ViewModel
            // state to stamp its `surface` param. Seeding after it would tag every open with the
            // PREVIOUS screen — worse than no param, because a wrong value is still countable.
            //
            // The `else` branch is not symmetry for its own sake. The ChatViewModel outlives the
            // dock, and the FULL-SCREEN chat route (AppNavRoute.AiChat, reachable from the drawer
            // and the Overview tab) is a different screen with nothing behind it. Without the
            // reset, a surface seeded on the Inbox tab stays set after the dock closes and
            // retargets that screen's writes into the system Inbox — and ships the inbox snapshot
            // from a screen that shows no inbox. Invariant: a surface is set only while the screen
            // it names is showing. ChatRoute seeds the same "no screen behind me" value on entry,
            // so the two ends of the invariant do not depend on each other.
            ReadScope {
                // Snapshotted for the body, exactly like the former plain `val` key.
                val surface = chatSurface
                LaunchedEffect(chatSheetOpen, chatSheetContextId, surface) {
                    if (chatSheetOpen) {
                        chatViewModel.sendIntent(
                            ChatScreenIntent.OnSetScreenContext(chatSheetContextId, surface)
                        )
                    } else {
                        // Surface only — the checklist id deliberately survives. Before screen-awareness
                        // existed this effect wrote nothing on close, so the id outlived the dock; the
                        // control arm's hintless writes are biased by that id, and moving where they land
                        // would be a regression inside the frozen baseline of a live A/B. The surface is
                        // the half that must go: it is what makes the Inbox and the day addressable.
                        chatViewModel.sendIntent(ChatScreenIntent.OnScreenSurfaceCleared)
                    }
                }
            }

            // Funnel: fire ai_chat_opened + screenView(CHAT) each time the inline dock opens.
            // Keyed on chatSheetOpen so it fires on the false→true transition only (the
            // ViewModel is a singleton — its init can't count per-open dock toggles).
            //
            // ai_chat_closed fires on the true→false transition only. `chatDockWasOpen` is plain
            // `remember` on purpose: after Activity recreation it starts false, so a dock restored
            // open (rememberSaveable) re-counts as an open but never as a close that did not happen.
            var chatDockWasOpen by remember { mutableStateOf(false) }
            LaunchedEffect(chatSheetOpen) {
                if (chatSheetOpen) {
                    chatDockWasOpen = true
                    chatViewModel.sendIntent(ChatScreenIntent.OnChatOpened(source = "dock"))
                } else if (chatDockWasOpen) {
                    chatDockWasOpen = false
                    chatViewModel.sendIntent(ChatScreenIntent.OnChatClosed(source = "dock"))
                }
            }

            // The full-screen chat (AppNavRoute.AiChat) closes when it stops being the top route —
            // popped, replaced by another drawer destination, or covered by a pushed screen. Tracked
            // here and not in ChatRoute's onDispose, which also runs on Activity recreation.
            var chatRouteWasTop by remember { mutableStateOf(false) }
            LaunchedEffect(currentTopRoute) {
                val chatRouteIsTop = currentTopRoute is AppNavRoute.AiChat
                if (chatRouteWasTop && !chatRouteIsTop) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnChatClosed(source = "screen"))
                }
                chatRouteWasTop = chatRouteIsTop
            }

            // Quick-action prefill seeds (resolved in Composable scope — stringResource is @Composable).
            val quickLinkPrefill = stringResource(Res.string.main_prompt_link_prefill)
            val quickRemindPrefill = stringResource(Res.string.main_prompt_remind_prefill)
            val quickPlanDayQuery = stringResource(Res.string.main_prompt_plan_day_query)
            // v2 Inbox tab only — "file every captured task into a project".
            val quickTriageInboxQuery = stringResource(Res.string.chat_prompt_triage_inbox_query)
            // Seed for the "✨ Create with AI" prompt chip on MainScreen: prefill only (the user
            // completes the topic and taps Send). "Create a checklist for …" hits the Layer-1
            // CreateChecklist trigger, so a create-preview card is shown on send.
            val quickCreateWithAiPrefill = stringResource(Res.string.main_create_with_ai_prefill)

            // Checklist-detail contextual quick-action seeds (resolved here — @Composable scope).
            // WHATS_MISSING / SUMMARY / ADD_ITEMS are reasoning queries sent immediately so the
            // agent (anchored to the open checklist) answers in the dock; REMIND only prefills the
            // input so the user completes the reminder phrase.
            val quickWhatsMissingQuery = stringResource(Res.string.checklist_prompt_whats_missing_query)
            val quickGenerateIdeasQuery = stringResource(Res.string.checklist_prompt_generate_ideas_query)
            val quickSummaryQuery = stringResource(Res.string.checklist_prompt_summary_query)
            val quickAddItemsQuery = stringResource(Res.string.checklist_prompt_add_items_query)
            // An empty project's "Let Gisti write the list".
            val writeListQuery = stringResource(Res.string.empty_ask_gisti_query)
            val quickChecklistRemindPrefill = stringResource(Res.string.checklist_prompt_remind_prefill)

            // Maps a home-screen prompt chip [GistiQuickAction] to its own chat flow.
            // All actions open the inline dock with NO checklist context (home = create-new).
            // - PHOTO / PDF: open dock + trigger the existing attachment picker; the attachment
            //   flow creates a checklist from the picked file (CreateChecklistFromAttachment).
            // - LINK / REMIND: open dock + prefill the input so the user completes the phrase.
            // - PLAN_DAY: open dock + prefill AND send immediately so the answer lands in the dock.
            val onQuickAction: (GistiQuickAction) -> Unit = { action ->
                // Clears the CHECKLIST (a home/tab chip is never about the list left behind) but
                // KEEPS the SCREEN: in v2 these chips live inside the shell dock, so wiping the
                // surface here is what used to make "Plan day" on the Calendar tab and "Triage
                // inbox" on the Inbox tab context-blind.
                //
                // Recomputed instead of reading the hoisted `chatSurface` because the two are NOT
                // the same value here: `chatSurface` is keyed on `chatSheetContextId`, which is
                // rememberSaveable and may still hold the checklist a previous chip left behind —
                // on Expanded two-pane that makes it ChecklistDetail. Passing openChecklistId=null
                // is what lets the Inbox/Agenda branch fire for a chip that is about the TAB.
                val chipSurface = chatSurfaceFor(navigator.backStack.toList(), navVariant, null)
                // The v2 shell is the only place a tab surface exists (chatSurfaceFor returns
                // Unknown for the control arm), so this doubles as "am I in the v2 shell".
                val inV2Shell = chipSurface != ChatSurface.Unknown
                chatViewModel.sendIntent(
                    ChatScreenIntent.OnSetScreenContext(
                        checklistId = null,
                        surface = chipSurface,
                    )
                )
                chatSheetContextId = null
                chatSheetContextLabel = null
                chatSheetOpen = true
                when (action) {
                    // "✨ Create with AI": describe-a-checklist-to-the-AI flow. Prefill only (no
                    // attachment, no auto-send) — the dock is already opened above; the user
                    // completes the topic after "Create a checklist for …" and taps Send, which
                    // hits the Layer-1 CreateChecklist preview.
                    GistiQuickAction.CREATE_WITH_AI ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickCreateWithAiPrefill))
                    GistiQuickAction.PHOTO ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPickAttachment(AttachmentSource.Image))
                    GistiQuickAction.PDF ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPickAttachment(AttachmentSource.Pdf))
                    GistiQuickAction.LINK ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickLinkPrefill))
                    GistiQuickAction.REMIND ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickRemindPrefill))
                    // forceAgent ONLY inside the v2 shell. The reasoning argument holds in both
                    // arms (a reasoning request routed through Layer 2 comes back as FindItems →
                    // "Nothing matches", Amplitude bug 2026-06-02), but MainScreen renders this
                    // same chip in the CONTROL arm, and flipping it there turns a 1-credit classify
                    // into an unconditional 3-credit agent turn inside the frozen baseline of the
                    // live nav_v2_arm A/B — a Free-tier cost change on a 100-credit lifetime
                    // wallet, and a contaminated credits-per-user read for the whole rollout.
                    // Control keeps classify-then-escalate; only the v2 tabs, where the agenda
                    // snapshot is what makes the answer worth the agent, pay the flat 3.
                    GistiQuickAction.PLAN_DAY ->
                        chatViewModel.sendIntent(
                            ChatScreenIntent.OnPrefillAndSend(quickPlanDayQuery, forceAgent = inV2Shell)
                        )
                    // v2 Inbox tab only — the whole point is a multi-step reasoning turn over the
                    // inbox snapshot, which Layer 2 cannot produce.
                    GistiQuickAction.TRIAGE_INBOX ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(quickTriageInboxQuery, forceAgent = true))
                }
            }

            // ── New-user activation bundle (unconditional since 2026-10-14; RC flag deleted) ──
            val activationAnalytics: AnalyticsTracker = koinInject()
            // Session edges for the notifications-off banner: a new session starts after >= 30 min
            // in the background (NotificationsBannerSession). Single activity → its START/STOP are
            // the app's foreground/background.
            val notificationsBannerSession: NotificationsBannerSession = koinInject()
            LifecycleEventEffect(Lifecycle.Event.ON_START) { notificationsBannerSession.onForeground() }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) { notificationsBannerSession.onBackground() }

            // The Home hints' own session, and the one offer per day they share with every other offer.
            val homeLaunchSession: HomeLaunchSession = koinInject()
            val homeHintJournal: HomeHintJournal = koinInject()
            LifecycleEventEffect(Lifecycle.Event.ON_START) { homeLaunchSession.onForeground() }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) { homeLaunchSession.onBackground() }

            // Hero typed input / chip → the flagship "turn anything into a checklist with AI"
            // flow: route to the Analyze screen with the topic prefilled and autoAnalyze = true,
            // so Gemini GENERATES the checklist items and the user lands on the result preview
            // (AI-generated items → edit → Create). This is the reliable item-generating path
            // (generate_checklist CF via AnalyzeRepository); the old Layer-1 local CreateChecklist
            // parser produced a title-only EMPTY checklist (no items) and was the wrong logic.
            // FIRST_AI_CHECKLIST_CREATED still fires from AnalyzeResultPreviewViewModel on confirm
            // (fromActivation flag), so the activation funnel is unbroken.
            val onActivationGenerate: (String) -> Unit = { prompt ->
                navigator.navigateToAnalyzeScreen(
                    initialText = prompt,
                    fillDefault = false,
                    autoAnalyze = true,
                )
            }
            val onActivationChipTapped: (String, String) -> Unit = { chipKey, prompt ->
                activationAnalytics.event(
                    AnalyticsEvents.Activation.CHIP_TAPPED,
                    mapOf(AnalyticsParams.CHIP_KEY to chipKey),
                )
                onActivationGenerate(prompt)
            }

            // Maps a checklist-detail contextual prompt chip [GistiChecklistAction] to its chat flow,
            // anchored to a SPECIFIC checklist. Called from:
            //  - the chips ABOVE the input on ChecklistDetailScreen (the dock isn't open yet → this
            //    opens it with that checklist as context), and
            //  - the chips inside the already-open dock (context is re-seeded to the same id).
            //
            // IMPORTANT (context-vs-send ordering): OnSetScreenContext is sent SYNCHRONOUSLY here,
            // immediately before OnPrefillAndSend. Both are sequential sendIntent() calls processed in
            // order by the ViewModel, so the agent request carries the checklist context. We do NOT
            // rely on the LaunchedEffect(chatSheetOpen, chatSheetContextId, chatSurface) declared
            // ABOVE (at the chatSurface block): it re-seeds the same pair, but only AFTER
            // recomposition — too late for the synchronous send in OnPrefillAndSend.
            val onChecklistQuickAction: (Long, String?, GistiChecklistAction) -> Unit = { checklistId, checklistName, action ->
                chatSheetContextId = checklistId
                chatSheetContextLabel = checklistName
                chatSheetOpen = true
                // ChecklistDetail explicitly, not the derived surface: an open list always wins,
                // and this path exists precisely because the list IS the context.
                chatViewModel.sendIntent(
                    ChatScreenIntent.OnSetScreenContext(checklistId, ChatSurface.ChecklistDetail)
                )
                when (action) {
                    // Reasoning chips: forceAgent=true routes straight to the reasoning agent,
                    // bypassing Layer 1/2 which mis-classify these as FindItems → "Nothing matches"
                    // (Amplitude bug, 2026-06-02). The agent uses read_checklist on the open list.
                    GistiChecklistAction.WHATS_MISSING ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(quickWhatsMissingQuery, forceAgent = true))
                    GistiChecklistAction.GENERATE_IDEAS ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(quickGenerateIdeasQuery, forceAgent = true))
                    GistiChecklistAction.SUMMARY ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(quickSummaryQuery, forceAgent = true))
                    GistiChecklistAction.ADD_ITEMS ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(quickAddItemsQuery, forceAgent = true))
                    // REMIND only pre-fills the input (user picks the time), so no send/classify.
                    GistiChecklistAction.REMIND ->
                        chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickChecklistRemindPrefill))
                }
            }

            // Context label for the sheet header: "Ask about «Grocery list»…"
            val chatDockAskAboutFmt = stringResource(Res.string.chat_dock_ask_about)

            // Pre-resolve all chat_* messages for the sheet side-effect handler.
            // stringResource() is @Composable so it must be called here (not inside LaunchedEffect).
            // Using the same pattern as ChatRoute.kt.
            val sm_unknownIntentHint = stringResource(Res.string.chat_unknown_intent_hint)
            val sm_genericError = stringResource(Res.string.chat_generic_error)
            val sm_applyError = stringResource(Res.string.chat_apply_error)
            val sm_extractFail = stringResource(Res.string.chat_extract_fail)
            val sm_ambiguousMatch = stringResource(Res.string.chat_ambiguous_match)
            val sm_notFound = stringResource(Res.string.chat_not_found)
            val sm_requiresPremium = stringResource(Res.string.chat_requires_premium)
            val sm_dispatchAdded = stringResource(Res.string.chat_dispatch_added)
            val sm_dispatchAddedTo = stringResource(Res.string.chat_dispatch_added_to)
            val sm_dispatchAddedManyTo = stringResource(Res.string.chat_dispatch_added_many_to)
            val sm_dispatchAddEmpty = stringResource(Res.string.chat_dispatch_add_empty)
            val sm_dispatchRenamed = stringResource(Res.string.chat_dispatch_renamed)
            val sm_dispatchDeleted = stringResource(Res.string.chat_dispatch_deleted)
            val sm_dispatchItemNotFound = stringResource(Res.string.chat_dispatch_item_not_found)
            val sm_dispatchCompleted = stringResource(Res.string.chat_dispatch_completed)
            val sm_dispatchAlreadyDone = stringResource(Res.string.chat_dispatch_already_done)
            val sm_dispatchCreatedEmpty = stringResource(Res.string.chat_dispatch_created_empty)
            val sm_dispatchCreatedFromAttachment = stringResource(Res.string.chat_dispatch_created_from_attachment)
            val sm_dispatchCreatedWithOne = stringResource(Res.string.chat_dispatch_created_with_one)
            val sm_dispatchCreatedWithMany = stringResource(Res.string.chat_dispatch_created_with_many)
            val sm_dispatchReminderSet = stringResource(Res.string.chat_dispatch_reminder_set)
            val sm_dispatchNoRemindersOnDay = stringResource(Res.string.chat_dispatch_no_reminders_on_day)
            val sm_dispatchMovedOne = stringResource(Res.string.chat_dispatch_moved_one)
            val sm_dispatchMovedMany = stringResource(Res.string.chat_dispatch_moved_many)
            val sm_dispatchFindBlank = stringResource(Res.string.chat_dispatch_find_blank)
            val sm_dispatchFindNoMatch = stringResource(Res.string.chat_dispatch_find_no_match)
            val sm_dispatchFindSuccess = stringResource(Res.string.chat_dispatch_find_success)
            val sm_dispatchOperationFailed = stringResource(Res.string.chat_dispatch_operation_failed)
            val sm_dispatchNoChecklists = stringResource(Res.string.chat_dispatch_no_checklists)
            val sm_dispatchNoChecklistMatch = stringResource(Res.string.chat_dispatch_no_checklist_match)
            val sm_dispatchFillLoadFailed = stringResource(Res.string.chat_dispatch_fill_load_failed)
            val sm_dispatchCompletedItemsRemoved = stringResource(Res.string.chat_dispatch_completed_items_removed)
            val sm_dispatchNoCompletedItems = stringResource(Res.string.chat_dispatch_no_completed_items)
            // move_item outcomes. Same sync rule as every key here — also lives in ChatRoute.kt's map.
            val sm_dispatchMovedItem = stringResource(Res.string.chat_dispatch_moved_item)
            val sm_dispatchMoveSameList = stringResource(Res.string.chat_dispatch_move_same_list)
            val sm_dispatchMoveBlocked = stringResource(Res.string.chat_dispatch_move_blocked)
            val sm_completionError = stringResource(Res.string.chat_completion_error)
            // F1 connectivity-aware error replies. Keep in step with ChatRoute.kt's map.
            val sm_errorOffline = stringResource(Res.string.chat_error_offline)
            val sm_errorService = stringResource(Res.string.chat_error_service)
            val sm_errorTimeout = stringResource(Res.string.chat_error_timeout)
            // Server-side REFUSAL (HTTP 400), not an outage — the only one of this family that
            // ships without a Retry chip. Same sync rule with ChatRoute.kt's map.
            val sm_errorMessageTooLong = stringResource(Res.string.chat_error_message_too_long)
            val sm_historyLoadError = stringResource(Res.string.chat_history_load_error)
            val sm_feedbackSubmitted = stringResource(Res.string.chat_feedback_submitted)
            val sm_feedbackBlankHint = stringResource(Res.string.chat_feedback_blank_hint)
            val sm_micPermissionDenied = stringResource(Res.string.chat_mic_permission_denied)
            val sm_voiceTooShort = stringResource(Res.string.chat_voice_too_short)
            val sm_recordingCancelled = stringResource(Res.string.chat_recording_cancelled)
            val sm_micHoldToRecord = stringResource(Res.string.chat_mic_hold_to_record)
            val sm_recordingFailed = stringResource(Res.string.chat_recording_failed)
            val sm_thumbUpThanks = stringResource(Res.string.chat_thumb_up_thanks)
            val sm_previewCancelled = stringResource(Res.string.chat_preview_cancelled_message)
            val sm_transcribing = stringResource(Res.string.chat_transcribing)
            val sm_transcribeEmpty = stringResource(Res.string.chat_transcribe_empty)
            val sm_transcribeError = stringResource(Res.string.chat_transcribe_error)
            val sm_agentRoundLimit = stringResource(Res.string.chat_agent_round_limit)
            // D1 reversible-action replies (Undo / move-to-list). A key missing from this map
            // renders as the raw key in the bubble — nothing fails, it just ships "chat_result_undone_add".
            val sm_resultUndoneAdd = stringResource(Res.string.chat_result_undone_add)
            val sm_resultUndoneComplete = stringResource(Res.string.chat_result_undone_complete)
            val sm_resultMovedTo = stringResource(Res.string.chat_result_moved_to)
            val sm_undoItemGone = stringResource(Res.string.chat_undo_item_gone)
            val sm_moveNoOtherLists = stringResource(Res.string.chat_move_no_other_lists)
            // D2 memory-of-choice disclosure. Same sync rule — also lives in ChatRoute.kt's map.
            val sm_resultRememberedList = stringResource(Res.string.chat_result_remembered_list)
            // Pre-existing gap found while wiring D2: emitted as a ShowAssistantMessage since D1 but
            // never added to either map, so every choice cancel printed the raw key into the bubble.
            val sm_choiceDismissed = stringResource(Res.string.chat_choice_dismissed_message)
            // The whole attach contour — both success replies and the entire error surface — plus the
            // blank-edit hint. Same gap: emitted, translated, never resolved, so the user read
            // "chat_dispatch_attached_one" where the confirmation should be. Guarded now by
            // ChatMessageKeyResolutionTest; keep both maps in step when adding to either.
            val sm_attachNoFiles = stringResource(Res.string.chat_attach_no_files)
            val sm_attachLimitReached = stringResource(Res.string.chat_attach_limit_reached)
            val sm_attachUnsupportedType = stringResource(Res.string.chat_attach_unsupported_type)
            val sm_attachAnalyzeEmpty = stringResource(Res.string.chat_attach_analyze_empty)
            val sm_attachAnalyzeFailed = stringResource(Res.string.chat_attach_analyze_failed)
            val sm_attachStoreFailed = stringResource(Res.string.chat_attach_store_failed)
            val sm_dispatchAttachedOne = stringResource(Res.string.chat_dispatch_attached_one)
            val sm_dispatchAttachedMany = stringResource(Res.string.chat_dispatch_attached_many)
            val sm_choiceEditEmptyHint = stringResource(Res.string.chat_choice_edit_empty_hint)

            // NOT remember()-ed. `stringResource` resolves asynchronously in Compose Multiplatform
            // and returns "" for the first frames; a remember() keyed on a SUBSET of these strings
            // caches the map while the rest are still empty, and those entries stay empty forever —
            // the reply then renders as an empty assistant bubble. (Found 2026-07-15 on :9090: the
            // dock keyed on 2 of ~40 strings and shipped a blank bubble for every dispatch result.)
            // Rebuilding a 40-entry map per recomposition is noise next to the canvas draw.
            val sheetMessages = run {
                mapOf(
                    "chat_unknown_intent_hint" to sm_unknownIntentHint,
                    "chat_generic_error" to sm_genericError,
                    "chat_apply_error" to sm_applyError,
                    "chat_extract_fail" to sm_extractFail,
                    "chat_ambiguous_match" to sm_ambiguousMatch,
                    "chat_not_found" to sm_notFound,
                    "chat_requires_premium" to sm_requiresPremium,
                    "chat_dispatch_added" to sm_dispatchAdded,
                    "chat_dispatch_added_to" to sm_dispatchAddedTo,
                    "chat_dispatch_added_many_to" to sm_dispatchAddedManyTo,
                    "chat_dispatch_add_empty" to sm_dispatchAddEmpty,
                    "chat_dispatch_renamed" to sm_dispatchRenamed,
                    "chat_dispatch_deleted" to sm_dispatchDeleted,
                    "chat_dispatch_item_not_found" to sm_dispatchItemNotFound,
                    "chat_dispatch_completed" to sm_dispatchCompleted,
                    "chat_dispatch_already_done" to sm_dispatchAlreadyDone,
                    "chat_dispatch_created_empty" to sm_dispatchCreatedEmpty,
                    "chat_dispatch_created_from_attachment" to sm_dispatchCreatedFromAttachment,
                    "chat_dispatch_created_with_one" to sm_dispatchCreatedWithOne,
                    "chat_dispatch_created_with_many" to sm_dispatchCreatedWithMany,
                    "chat_dispatch_reminder_set" to sm_dispatchReminderSet,
                    "chat_dispatch_no_reminders_on_day" to sm_dispatchNoRemindersOnDay,
                    "chat_dispatch_moved_one" to sm_dispatchMovedOne,
                    "chat_dispatch_moved_many" to sm_dispatchMovedMany,
                    "chat_dispatch_find_blank" to sm_dispatchFindBlank,
                    "chat_dispatch_find_no_match" to sm_dispatchFindNoMatch,
                    "chat_dispatch_find_success" to sm_dispatchFindSuccess,
                    "chat_dispatch_operation_failed" to sm_dispatchOperationFailed,
                    "chat_dispatch_no_checklists" to sm_dispatchNoChecklists,
                    "chat_dispatch_no_checklist_match" to sm_dispatchNoChecklistMatch,
                    "chat_dispatch_fill_load_failed" to sm_dispatchFillLoadFailed,
                    "chat_dispatch_completed_items_removed" to sm_dispatchCompletedItemsRemoved,
                    "chat_dispatch_no_completed_items" to sm_dispatchNoCompletedItems,
                    "chat_dispatch_moved_item" to sm_dispatchMovedItem,
                    "chat_dispatch_move_same_list" to sm_dispatchMoveSameList,
                    "chat_dispatch_move_blocked" to sm_dispatchMoveBlocked,
                    "chat_completion_error" to sm_completionError,
                    "chat_error_offline" to sm_errorOffline,
                    "chat_error_service" to sm_errorService,
                    "chat_error_timeout" to sm_errorTimeout,
                    "chat_error_message_too_long" to sm_errorMessageTooLong,
                    "chat_history_load_error" to sm_historyLoadError,
                    "chat_feedback_submitted" to sm_feedbackSubmitted,
                    "chat_feedback_blank_hint" to sm_feedbackBlankHint,
                    "chat_mic_permission_denied" to sm_micPermissionDenied,
                    "chat_voice_too_short" to sm_voiceTooShort,
                    "chat_recording_cancelled" to sm_recordingCancelled,
                    "chat_mic_hold_to_record" to sm_micHoldToRecord,
                    "chat_recording_failed" to sm_recordingFailed,
                    "chat_thumb_up_thanks" to sm_thumbUpThanks,
                    "chat_preview_cancelled_message" to sm_previewCancelled,
                    "chat_transcribing" to sm_transcribing,
                    "chat_transcribe_empty" to sm_transcribeEmpty,
                    "chat_transcribe_error" to sm_transcribeError,
                    "chat_agent_round_limit" to sm_agentRoundLimit,
                    "chat_result_undone_add" to sm_resultUndoneAdd,
                    "chat_result_undone_complete" to sm_resultUndoneComplete,
                    "chat_result_moved_to" to sm_resultMovedTo,
                    "chat_undo_item_gone" to sm_undoItemGone,
                    "chat_move_no_other_lists" to sm_moveNoOtherLists,
                    "chat_result_remembered_list" to sm_resultRememberedList,
                    "chat_choice_dismissed_message" to sm_choiceDismissed,
                    "chat_attach_no_files" to sm_attachNoFiles,
                    "chat_attach_limit_reached" to sm_attachLimitReached,
                    "chat_attach_unsupported_type" to sm_attachUnsupportedType,
                    "chat_attach_analyze_empty" to sm_attachAnalyzeEmpty,
                    "chat_attach_analyze_failed" to sm_attachAnalyzeFailed,
                    "chat_attach_store_failed" to sm_attachStoreFailed,
                    "chat_dispatch_attached_one" to sm_dispatchAttachedOne,
                    "chat_dispatch_attached_many" to sm_dispatchAttachedMany,
                    "chat_choice_edit_empty_hint" to sm_choiceEditEmptyHint,
                )
            }

            // Sheet side-effect handler — mirrors ChatRoute logic exactly.
            // Audio recorder for the inline dock (mirrors ChatRoute). The mic gesture is the only
            // caller of .start(); onResult/onError feed OnVoiceRecordingStopped back to the VM,
            // one terminal callback per press (VoicePressTerminalGate).
            val sheetVoicePressGate = remember { VoicePressTerminalGate() }
            val sheetAudioRecorder = rememberAudioRecorderLauncher(
                onResult = { result ->
                    if (sheetVoicePressGate.tryDeliver()) {
                        chatViewModel.sendIntent(ChatScreenIntent.OnVoiceRecordingStopped(
                            recordingPath = result?.filePath,
                            mimeType = result?.mimeType ?: "audio/m4a",
                        ))
                    } else {
                        logger.warning("ChatVoice", "Dropped a second recorder result for one press")
                    }
                },
                onError = { errorCode ->
                    val reason = logVoiceRecorderError(logger, errorCode)
                    if (sheetVoicePressGate.tryDeliver()) {
                        chatViewModel.sendIntent(
                            ChatScreenIntent.OnVoiceRecordingStopped(recordingPath = null, cancelReason = reason)
                        )
                    }
                },
            )
            // Finger lifted: a release that outran a pending start (permission prompt) drops the
            // recording UI now; the press's single terminal callback still arrives later.
            val endSheetVoicePress: (Boolean) -> Unit = { cancel ->
                endVoicePress(sheetVoicePressGate, sheetAudioRecorder, cancel) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnVoicePressReleasedBeforeStart)
                }
            }
            // The ONE start of a dock recording, shared by the input rows' press-and-hold mic and the
            // v2 Ask pill's mic (tap-to-start). Flips isRecording first, then opens the press gate and
            // starts the recorder, which owns the permission request.
            val startSheetVoicePress: () -> Unit = {
                chatViewModel.sendIntent(ChatScreenIntent.OnVoiceRecordingStarted)
                sheetVoicePressGate.onPressStarted()
                sheetAudioRecorder.start()
            }

            // rememberUpdatedState, NOT the map directly: LaunchedEffect captures its lambda ONCE
            // (key = chatViewModel), and Compose Resources resolve asynchronously — on the first
            // frame every stringResource is still "". A directly-captured map freezes those empty
            // values for the lifetime of the collector, so every reply rendered as a blank bubble
            // while the strings were long since loaded. Same stale-closure trap as the former wasmJs
            // FilePicker callbacks (project memory: filepicker-rememberupdatedstate-closure-trap).
            val currentSheetMessages by rememberUpdatedState(sheetMessages)
            // Bumped on every ChatScreenSideEffect.OutOfCreditsRefused — the out-of-credits banner
            // pulses on each change. UI-local: a one-shot reaction, not screen state.
            var dockOutOfCreditsNudge by remember { mutableIntStateOf(0) }
            LaunchedEffect(chatViewModel) {
                chatViewModel.sideEffect.collect { effect ->
                    when (effect) {
                        is ChatScreenSideEffect.ShowSnackbar -> {
                            val text = currentSheetMessages[effect.messageKey] ?: effect.messageKey
                            snackbarHostState.showSnackbar(text)
                        }
                        is ChatScreenSideEffect.ShowAssistantMessage -> {
                            val template = currentSheetMessages[effect.messageKey] ?: effect.messageKey
                            val resolved = applyFormatArgsLocal(template, effect.args)
                            chatViewModel.sendIntent(
                                ChatScreenIntent.AppendAssistantMessage(
                                    text = resolved,
                                    linkedChecklistId = effect.linkedChecklistId,
                                    askAiForText = effect.askAiForText,
                                    retryText = effect.retryText,
                                    routedLayer = effect.routedLayer,
                                )
                            )
                        }
                        ChatScreenSideEffect.NavigateBack -> {
                            // "Back" inside panel = collapse the inline panel
                            chatSheetOpen = false
                        }
                        is ChatScreenSideEffect.NavigateToChecklist -> {
                            chatSheetOpen = false
                            navigator.navigateToChecklistDetail(effect.checklistId)
                        }
                        is ChatScreenSideEffect.NavigateToPaywall -> {
                            // Forward the effect's own tag — the old hardcoded "chat_sheet_credits"
                            // described the credits chip and would mislabel every out-of-credits
                            // CTA tap as an unprompted chip tap.
                            navigator.navigateToPaywall(source = effect.source)
                        }
                        is ChatScreenSideEffect.OpenFilePicker -> Unit // handled via trigger-flag
                        // Refused send (402): the banner is already in state; this bump is what
                        // pulses it and re-announces "Not sent." (read by the dock / overlay
                        // banner slots as their nudgeKey).
                        ChatScreenSideEffect.OutOfCreditsRefused -> dockOutOfCreditsNudge++
                        // Web guest tapped "Sign in" on the banner: the same flow as the drawer's
                        // sign-in, including its failure snackbar.
                        ChatScreenSideEffect.RequestGoogleSignIn -> handleSignIn()
                    }
                }
            }

            // (The screen-context seed effect lives further up, immediately BEFORE the
            // ai_chat_opened effect — that ordering is what makes its `surface` param truthful.)

            // Panel help sheet flag — shown when the "?" banner icon is tapped
            var chatPanelHelpSheetOpen by remember { mutableStateOf(false) }

            // Auto-focus on expand is now owned by GistiExpandableDockContent (it focuses this
            // requester when the dock settles to Expanded — it has the exact drag state). App only
            // creates the shared requester and hands it to the input row.
            val chatInputFocusRequester = remember { FocusRequester() }
            // Separate requester for the FULL overlay's own input node (the dock input still exists
            // beneath the opaque overlay — a shared requester would let the two ChatInputRows fight
            // over focus). The overlay clears focus on open/close instead of auto-raising the keyboard.
            val chatFullInputFocusRequester = remember { FocusRequester() }

            // Sheet local state: recording timer, drag-cancel, attachment sheet flag
            var chatSheetDragCancel by remember { mutableStateOf(false) }
            var chatSheetAttachmentSheet by remember { mutableStateOf(false) }
            var chatSheetRecordingMs by remember { mutableLongStateOf(0L) }
            LaunchedEffect(chatIsRecording) {
                if (chatIsRecording) {
                    chatSheetRecordingMs = 0L
                    while (true) {
                        delay(1_000L)
                        chatSheetRecordingMs += 1_000L
                    }
                } else {
                    chatSheetRecordingMs = 0L
                }
            }

            // Sheet file pickers — same pattern as ChatRoute
            val sheetImagePicker = rememberFilePickerLauncher(type = FilePickerType.IMAGE) { result ->
                if (result != null) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPicked(ChatAttachment(result.filePath, result.mimeType ?: "image/*", result.fileName, 0L)))
                }
                chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPickerTriggered)
            }
            val sheetPdfPicker = rememberFilePickerLauncher(type = FilePickerType.PDF) { result ->
                if (result != null) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPicked(ChatAttachment(result.filePath, result.mimeType ?: "application/pdf", result.fileName, 0L)))
                }
                chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPickerTriggered)
            }
            val sheetTextPicker = rememberFilePickerLauncher(type = FilePickerType.TEXT) { result ->
                if (result != null) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPicked(ChatAttachment(result.filePath, result.mimeType ?: "text/plain", result.fileName, 0L)))
                }
                chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPickerTriggered)
            }
            val sheetAudioPicker = rememberFilePickerLauncher(type = FilePickerType.AUDIO) { result ->
                if (result != null) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPicked(ChatAttachment(result.filePath, result.mimeType ?: "audio/*", result.fileName, 0L)))
                }
                chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPickerTriggered)
            }
            // sheetAudioRecorder is declared above the SideEffect collector — do not re-declare it here.
            LaunchedEffect(chatAttachmentPickerType) {
                when (chatUiState.attachmentPickerType) {
                    AttachmentSource.Image -> sheetImagePicker.launch()
                    AttachmentSource.Pdf -> sheetPdfPicker.launch()
                    AttachmentSource.Text -> sheetTextPicker.launch()
                    AttachmentSource.Audio -> sheetAudioPicker.launch()
                    null -> Unit
                }
                if (chatUiState.attachmentPickerType != null) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnAttachmentPickerTriggered)
                }
            }

            // Voice call: one ViewModel for the whole app (Activity-scoped), so a call survives every
            // navigation below the overlay; its entry gate reads the platform and the client flag.
            val voiceCallViewModel: VoiceCallViewModel = koinViewModel()
            // Not `by`: read only inside HomeTabRoute's `covered`, never in this body.
            val voiceCallState = voiceCallViewModel.uiState.collectAsState()
            val voiceCapabilities: VoiceCapabilities = koinInject()
            val remoteConfigProvider: RemoteConfigProvider = koinInject()
            val isDebugBuild: Boolean = koinInject(named("isDebugBuild"))

            // Voice call entries: the Ask pill's call button (V2NavigationShell `onStartVoiceCall`), the
            // chat composer's (ChatInputRow `onCallClick`) and the onboarding's Call (its route gets
            // `voiceCallAvailable`; the start goes through the ShellLaunch hand-off below) — ONE gate.
            // Each lambda is null when the platform has no call (web, iOS) or the client flag
            // `voice_call_enabled` is off (default: on in debug, off in release); a null hides the button.
            val voiceCallAvailable = voiceCapabilities.isCallSupported &&
                remoteConfigProvider.getBoolean(
                    RemoteConfigKeys.VOICE_CALL_ENABLED,
                    RemoteConfigDefaults.voiceCallEnabled(isDebugBuild),
                )
            val startVoiceCall: (() -> Unit)? = if (voiceCallAvailable) {
                { voiceCallViewModel.onAction(VoiceCallAction.Start(surface = VOICE_CALL_SURFACE_PILL)) }
            } else {
                null
            }
            val startVoiceCallFromChat: (() -> Unit)? = if (voiceCallAvailable) {
                { voiceCallViewModel.onAction(VoiceCallAction.Start(surface = VOICE_CALL_SURFACE_CHAT)) }
            } else {
                null
            }
            Box(modifier = Modifier.fillMaxSize()) {

            // List-detail two-pane on Medium/Expanded windows.
            val sceneStrategy = rememberListDetailSceneStrategy<NavKey>()

            // All back-stack values below are lazy `derivedStateOf` delegates (PERF note at
            // currentTopRoute): each is read only where it is consumed, never in this body.
            val selectedDestination by remember(navigator) { derivedStateOf {
                val topLevel = navigator.backStack.findLast { key ->
                    key is AppNavRoute.Main || key is AppNavRoute.Today ||
                    key is AppNavRoute.Calendar || key is AppNavRoute.AiChat ||
                    key is AppNavRoute.UpdateFeed || key is AppNavRoute.Settings
                }
                when (topLevel) {
                    is AppNavRoute.Today -> DrawerDestination.Today
                    is AppNavRoute.Calendar -> DrawerDestination.Calendar
                    is AppNavRoute.AiChat -> DrawerDestination.AiChat
                    is AppNavRoute.UpdateFeed -> DrawerDestination.UpdateFeed
                    is AppNavRoute.Settings -> DrawerDestination.Settings
                    else -> DrawerDestination.Main
                }
            } }

            val showShell by remember(navigator) { derivedStateOf {
                navigator.backStack.any { key ->
                    key is AppNavRoute.Main || key is AppNavRoute.Today ||
                    key is AppNavRoute.Calendar || key is AppNavRoute.AiChat ||
                    key is AppNavRoute.UpdateFeed || key is AppNavRoute.Settings
                }
            } }

            // ── v2 shell computations (parallel to selectedDestination / showShell above) ─────
            // Written as SIBLINGS of the three control-arm blocks rather than as branches inside
            // them: the control-arm blocks stay textually identical to their pre-experiment form,
            // which is the cheapest possible proof that the baseline did not move. Everything below
            // is inert while navVariant == CONTROL (showV2Shell is false and nothing reads the rest).

            // True while ANY v2 tab route is anywhere in the stack — mirrors showShell's .any {} so the
            // shell stays mounted (and the tab state alive) under a pushed detail screen.
            // Read in this body (showV2Shell), which is fine: as a derived value it only invalidates
            // the root when the answer flips, and a tab switch keeps it true.
            val v2AnyTabInStack by remember(navigator) {
                derivedStateOf { navigator.backStack.any(::isV2TabRoute) }
            }

            // findLast, not last (see [v2TabFor]): on Expanded two-pane a ChecklistDetail sits on
            // top while Main still renders in the list pane, and the bar must keep pointing at the
            // tab underneath.
            val v2SelectedTab by remember(navigator) {
                derivedStateOf { v2TabFor(navigator.backStack) }
            }

            // Chrome visibility is decided by the TOP entry (unlike showV2Shell): the bar and the FAB
            // must not float over ChecklistDetail / AiChat / Settings pushed on top of a tab.
            val v2BarVisible by remember(navigator) {
                derivedStateOf { isV2TabRoute(navigator.backStack.lastOrNull()) }
            }

            // Swallow-BACK gate of the Inbox entry; read only inside that entry's content.
            val v2InboxOnTop by remember(navigator) {
                derivedStateOf { navigator.backStack.lastOrNull() is AppNavRoute.Inbox }
            }

            val showV2Shell = navVariant == NavVariant.V2 && v2AnyTabInStack

            // ── v2 in-place chat / create surfaces ───────────────────────────────────────────
            // Both flags are owned HERE rather than by V2NavigationShell because several unrelated
            // surfaces raise them — the shell's two FABs, ChecklistDetail's top-bar action, and the
            // Projects tab's prompt chips — and every one of them must drive the SAME dock. A flag
            // per surface is how you end up with two docks stacked on one screen.
            //
            // The chat used to be a ROUTE in v2 (navigateToAiChat), which made the assistant a place
            // you go instead of help you get: the screen the question was about disappeared behind
            // it. It now opens over the current screen via V2ChatDockOverlay.
            var v2ChatDockOpen by remember { mutableStateOf(false) }
            // "The chat dock has begun leaving", reported by the overlay at the START of its exit
            // rather than at the end. The shell's raised AI button reads `chatOpen` to decide whether
            // it is handed over to the dock, and the dock only clears v2ChatDockOpen once the pixels
            // have stopped — so on this flag alone the button waited out the whole 160ms exit before
            // starting its own 140ms return, and the middle of the bar sat empty in between. Opening
            // overlaps by construction; closing has to be told to.
            //
            // It goes back to false on an interrupted exit (the user catches the dock and pulls it
            // up), which is why it is the overlay that owns the transitions and not, say, a timer.
            var v2ChatDockClosing by remember { mutableStateOf(false) }
            // Whether the chat opens with the keyboard up. Set by the entries that mean "I want to
            // type" next to `v2ChatDockOpen = true`; everything else (the cloud, the mic, a photo
            // chip, a hand-off that already sends) opens the page as it is. Reset on close.
            var v2ChatRaiseKeyboard by remember { mutableStateOf(false) }
            // One reset for every path that closes the dock from OUTSIDE the overlay — a route
            // change, a tab tap, opening the capture dock. Those unmount the overlay without it ever
            // finishing an exit, so its last report would stay latched and the NEXT open would skip
            // the hand-off animation. Keyed on the flag the overlay is mounted by, so there is
            // exactly one place to keep in sync instead of one per call site.
            LaunchedEffect(v2ChatDockOpen) {
                if (!v2ChatDockOpen) {
                    v2ChatDockClosing = false
                    v2ChatRaiseKeyboard = false
                }
                // Same single place for the dock's recording: a tap-started one (the Ask pill's mic)
                // has no finger whose release would end it, so the dock leaving — by ANY path — must
                // cancel it, or the microphone keeps running behind a closed dock. The cancel comes
                // back as an ordinary terminal callback → "Recording cancelled" snackbar.
                if (shouldCancelVoiceWhenDockGone(v2ChatDockOpen, chatUiState.isRecording)) {
                    endSheetVoicePress(true)
                }
            }
            // Backgrounded mid-recording with the dock up: nobody can tap stop, and Android silences
            // a background microphone anyway. Only a recorder that is really capturing — a start
            // still behind the permission dialog must survive it (see shouldCancelVoiceOnBackground).
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                if (shouldCancelVoiceOnBackground(
                        dockOpen = v2ChatDockOpen,
                        recordingInViewModel = chatUiState.isRecording,
                        recorderCapturing = sheetAudioRecorder.isRecording(),
                    )
                ) {
                    endSheetVoicePress(true)
                }
            }
            // The Inbox capture dock. Held HERE, not inside the Inbox screen, for one reason: the
            // FABs are shell chrome drawn above the screen, so they have to hide while the dock is
            // up — and the shell can only know that if the flag lives above both of them. Passing a
            // one-way "open" signal down instead would leave the "+" FAB floating over its own dock.
            var v2CreateDockOpen by remember { mutableStateOf(false) }
            // Monotonic "go home" signal for the Inbox tab's pager. A counter rather than a Boolean:
            // the screen reacts to a CHANGE of key, so a flag would have to be reset by the receiver
            // and a second tap on the same tab would emit the same value and do nothing.
            var v2InboxHomeSignal by remember { mutableIntStateOf(0) }

            // The Calendar tab must show its "My day" page, whichever one it was left on. The screen spends it.
            var openMyDayPage by remember { mutableStateOf(false) }

            // The v2 Ask pill's mic: open the chat dock ALREADY RECORDING. Pass it to
            // V2NavigationShell as `onOpenChatVoice`.
            //
            // Tap-to-start, tap-to-stop: the pill cannot hold a finger down, so the recording is ended
            // by the dock's own mic, which already treats a tap during a recording as "finish & save".
            //
            // The recorder starts HERE, inside the tap, not through a signal the dock picks up after
            // it mounts. The recorder lives in this scope already (the dock only renders isRecording),
            // and on the web getUserMedia should run as close to the user gesture as possible — a
            // hop through composition would put at least a frame between them. Calling it directly
            // also makes it one-shot by construction: a lambda cannot re-fire on recomposition the
            // way a Boolean key would.
            //
            // Analytics: the same event the FAB/pill emits, told apart by `source`; the dock's
            // ai_chat_opened (source="dock") and VOICE_STARTED follow on their usual paths.
            // [checklistId] / [name] bind the chat to one project (its own bottom line, its empty
            // screen); null = the tab's pill, about nothing in particular.
            val openChatRecording: (String, Long?, String?) -> Unit = { source, checklistId, name ->
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to source),
                )
                chatSheetContextId = checklistId
                chatSheetContextLabel = name
                v2CreateDockOpen = false
                v2ChatDockOpen = true
                when (chatUiState.voiceEntryDecision()) {
                    VoiceEntryDecision.StartRecording -> startSheetVoicePress()
                    // Not silent: the dock opens onto the reason (recording / "Transcribing…" in the
                    // input, or the pending question's chips).
                    VoiceEntryDecision.OpenOnly -> logger.info(
                        "ChatVoice",
                        "Pill mic opened the dock without recording: recording=${chatUiState.isRecording} " +
                            "transcribing=${chatUiState.isTranscribing} question=${chatUiState.pendingChoice != null}",
                    )
                }
            }
            val openChatInVoice: () -> Unit = { openChatRecording("pill_mic", null, null) }

            // The two faster ways to fill an EMPTY project, from its Inbox page and its own screen.
            // Both land in the chat about that project, so the items go into it, not into a new list.
            val projectStart = ProjectStartActions(
                onAskGisti = { checklistId, name ->
                    chatSheetContextId = checklistId
                    chatSheetContextLabel = name
                    v2CreateDockOpen = false
                    v2ChatDockOpen = true
                    // Seeded synchronously: the effect that mirrors the context runs only after
                    // recomposition, too late for the message sent on the next line.
                    chatViewModel.sendIntent(
                        ChatScreenIntent.OnSetScreenContext(checklistId, ChatSurface.ChecklistDetail)
                    )
                    chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(writeListQuery, forceAgent = true))
                },
                onVoice = { checklistId, name -> openChatRecording("project_empty_mic", checklistId, name) },
            )

            // The Ask pill's cloud: the same chat as the pill's text, without the keyboard — a look at
            // the start screen or the last answer. Its own `source` keeps the two taps apart.
            val openChatFromCloud: () -> Unit = {
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to "pill_cloud"),
                )
                // Same context reset and capture-dock close as the pill's plain tap (onOpenChat).
                chatSheetContextId = null
                chatSheetContextLabel = null
                v2CreateDockOpen = false
                v2ChatDockOpen = true
            }

            // A quick action asked for on a screen of the v2 shell, with the chat not open yet. [onQuickAction]
            // only fills or sends the message: the chat itself opens here, over that screen.
            // [topic] finishes the sentence of "Create with AI".
            val openChatForAction: (GistiQuickAction, String, String?) -> Unit = { action, source, topic ->
                onQuickAction(action)
                if (action == GistiQuickAction.CREATE_WITH_AI && !topic.isNullOrBlank()) {
                    chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickCreateWithAiPrefill + topic))
                }
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to source),
                )
                v2CreateDockOpen = false
                v2ChatRaiseKeyboard = action.leavesSentenceOpen()
                v2ChatDockOpen = true
            }

            // The chat from a project's own screen: its "Ask Gisti about this list" row (or the top-bar
            // action of the weekly view) with the keyboard, its cloud without. Each entry has its own
            // `source`: without one, chat opens from a project would have no event at all.
            //
            // Binds the chat to THIS checklist before opening it. `chatSheetContextId` is
            // rememberSaveable and survives route changes, so without this the chat would have no
            // context or still point at the list left behind. The name comes from the screen: the chat
            // page shows it above the composer.
            //
            // Opens the page OVER the checklist instead of pushing the chat route: "what am I missing
            // here?" only makes sense while "here" is one swipe away.
            val openChatAboutList: (String, Boolean, Long, String) -> Unit = { source, raiseKeyboard, checklistId, name ->
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to source),
                )
                chatSheetContextId = checklistId
                chatSheetContextLabel = name
                v2ChatRaiseKeyboard = raiseKeyboard
                v2ChatDockOpen = true
            }

            /**
             * Checklist the Inbox pager is settled on, held HERE rather than inside the Inbox entry.
             *
             * Opening a checklist pushes the detail route over that entry, and coming back neither its
             * composition nor its ViewModel survives — verified on an emulator, where seeding the
             * pager from the ViewModel's own selected page still landed on the Inbox. This composable
             * is the nearest scope that outlives the push, so the anchor lives at this level and the
             * screen only reports changes to it.
             *
             * rememberSaveable, so the page also survives process death and a configuration change.
             * Null means "no anchor yet" and resolves to page 0, which is the Inbox by construction.
             */
            var v2InboxAnchorChecklistId by rememberSaveable { mutableStateOf<Long?>(null) }
            // Any route change closes both docks — each is anchored to the screen it was opened over,
            // so carrying one onto the next screen leaves a stale context (a chat banner reading
            // "Ask about <list>", or a capture input aimed at a page that is no longer showing).
            // Mirrors the control arm's routeCollapseSignal, which collapses each screen's own dock
            // back to Peek for the same reason.
            //
            // One exception: the route a shell hand-off (ShellLaunch.OpenChat, below) opened the chat
            // dock ON. The hand-off is acted on in the frame the v2 root is re-applied, i.e. the same
            // frame this effect re-keys on the new top route — and the launch order of two effects
            // keyed in one frame is not something to lean on. The spared route makes it irrelevant:
            // whichever of the two runs first, the dock opened on THIS route stays open, and the
            // marker is spent on the first route change it survives.
            var v2DockLaunchRoute by remember { mutableStateOf<Any?>(null) }
            ReadScope {
                val topRoute = currentTopRoute
                LaunchedEffect(topRoute) {
                    val spareDock = v2DockLaunchRoute != null && v2DockLaunchRoute == topRoute
                    v2DockLaunchRoute = null
                    if (!spareDock) {
                        v2ChatDockOpen = false
                        v2CreateDockOpen = false
                    }
                }
            }

            // The gap every v2 tab leaves above the shell's bottom plate, at every width. The plate itself is
            // outside the content and its insets are consumed there, so nothing else is reserved.
            val v2FabBandPadding = if (navVariant == NavVariant.V2) V2ShellMetrics.FabBandPadding else 0.dp

            val homeViewHolder: HomeViewHolder = koinInject()
            val openCapture: () -> Unit = {
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CREATE_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to "pinned_bar"),
                )
                // Both are bottom docks: never two at once.
                v2ChatDockOpen = false
                v2CreateDockOpen = true
            }

            // "Ask Gisti" in a capture dock: what was typed goes to the chat as a message, about the project
            // the dock was aimed at. The dock keeps the text until the message is really in the chat.
            val askGistiFromCapture: (AskGistiRequest) -> Unit = { request ->
                analyticsTracker.event(
                    AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                    mapOf(AnalyticsParams.SOURCE to "capture_dock"),
                )
                chatSheetContextId = request.checklistId
                chatSheetContextLabel = request.projectName
                v2CreateDockOpen = false
                v2ChatRaiseKeyboard = request.text.isEmpty()
                v2ChatDockOpen = true
                if (request.text.isNotEmpty()) {
                    // Synchronously, like projectStart above: the mirroring effect would be too late.
                    chatViewModel.sendIntent(
                        ChatScreenIntent.OnSetScreenContext(
                            request.checklistId,
                            chatSurfaceFor(navigator.backStack.toList(), navVariant, request.checklistId),
                        )
                    )
                    scope.launch {
                        val taken = handOverToChat(request.text, chatViewModel.screenState.map { it.messages }) {
                            chatViewModel.sendIntent(ChatScreenIntent.OnPrefillAndSend(request.text, forceAgent = true))
                        }
                        if (taken) {
                            request.onAccepted()
                        } else {
                            // The chat is busy with the previous turn. The user sees that, and the text waits in the dock.
                            logger.warning("Capture", "Ask Gisti: the chat did not take the message, the draft stays")
                        }
                    }
                }
            }

            // "Add widget" on the "Notifications are off" card: pin Today, or show how to do it by hand.
            val widgetPinner: DeskWidgetPinner = koinInject()
            val addTodayWidget: () -> Unit = {
                scope.launch {
                    val outcome = if (widgetPinner.isPinSupported()) {
                        widgetPinner.requestPin(
                            DeskExportSpec(DeskTileKind.Today, DeskTileKind.Today.defaultSize, DeskTileBinding.None, sourceTileId = null)
                        )
                    } else {
                        DeskExportOutcome.Unsupported
                    }
                    when (outcome) {
                        DeskExportOutcome.Pinned -> snackbarHostState.showSnackbar(getString(Res.string.desk_msg_pinned))
                        DeskExportOutcome.Cancelled -> Unit
                        DeskExportOutcome.Unsupported, DeskExportOutcome.Failed -> showWidgetInstruction = true
                    }
                }
            }

            // Re-root the stack at Inbox once per process, the first time a tab route appears.
            // The control arm never executes this (guarded on navVariant).
            //
            // Plain `remember`, deliberately NOT rememberSaveable: the flag guards the back stack of
            // the AppNavigator SINGLETON, which is re-created (and re-seeded with Splash) on process
            // death. A saved `true` would outlive the stack it describes and skip the rewrite on the
            // next cold start, landing the user on Projects instead of Inbox. Plain remember resets
            // in lockstep with the navigator. A recomposition-only reset (Activity recreate, where
            // the navigator DOES survive) is harmless — the `none { Inbox }` guard makes a re-run a
            // no-op.
            var v2RootApplied by remember { mutableStateOf(false) }
            LaunchedEffect(navVariant, v2AnyTabInStack) {
                if (navVariant == NavVariant.V2 && v2AnyTabInStack && !v2RootApplied) {
                    v2RootApplied = true
                    if (navigator.backStack.none { it is AppNavRoute.Inbox }) {
                        val mainIdx = navigator.backStack.indexOfFirst { it is AppNavRoute.Main }
                        // Never clear() then add(): NavDisplay requires a non-empty stack at ALL
                        // times, not just at first composition (the same reason
                        // AppNavigatorImpl.replaceStack sets [0] first and only then trims).
                        if (mainIdx == 0) {
                            navigator.backStack[0] = AppNavRoute.Inbox
                        } else {
                            navigator.backStack.add(0, AppNavRoute.Inbox)
                        }
                    }
                }
            }

            // POP to the Inbox root: the first half of every tab change, and all of "Add task" from a tab
            // that has no capture dock of its own.
            val popToInboxRoot: () -> Unit = {
                // POP to the Inbox root, then push the tab — never a bare push. Every top-level nav
                // helper in this app is pushLaunchSingleTop, so a bottom bar wired to them would grow
                // the stack on each tap and Android BACK would walk the tab history instead of
                // returning home. This is the Main branch's pop-to-existing idiom generalised to all
                // four tabs, and it keeps each tab exactly one entry deep.
                navigator.backStack.trimToInboxRoot()
            }

            // The plate's "Add task" on Projects, Overview and the Home desk. The capture dock lives in the
            // Inbox screen, so the task is written there, into the Inbox itself.
            val addTaskToInbox: () -> Unit = {
                if (navigator.backStack.lastOrNull() !is AppNavRoute.Inbox) {
                    // Spare the Inbox from the route-change dock closer (see v2DockLaunchRoute).
                    v2DockLaunchRoute = AppNavRoute.Inbox
                    // Not the project page the Inbox pager was left on.
                    v2InboxAnchorChecklistId = null
                    popToInboxRoot()
                    v2InboxHomeSignal++
                }
                if (homeViewHolder.view.value == HomeView.Desk) {
                    // Borrows the list for the dock: closing the dock returns to the desk.
                    homeViewHolder.openTransientCapture(dockAlreadyOpen = v2CreateDockOpen, onOpened = openCapture)
                } else {
                    openCapture()
                }
            }

            val v2OnNavigate: (String) -> Unit = { dest ->
                // Both docks close on a tab tap. LaunchedEffect(currentTopRoute) already does this for
                // every route CHANGE, but a rail/drawer tab is reachable while a dock is open (the
                // overlay no longer covers the chrome on Medium/Expanded), and tapping the tab you are
                // already on changes no route at all — so without this the dock would survive the tap,
                // anchored to a screen the user has just left.
                v2ChatDockOpen = false
                v2CreateDockOpen = false

                popToInboxRoot()
                when (dest) {
                    // The root itself — popping above was most of the job, but the Inbox tab hosts a
                    // PAGER whose page lives inside the screen and survives the pop. Without this
                    // signal a tap on the tab named "Inbox" lands on whatever project page was open
                    // last, and the only way back to the actual inbox is a swipe.
                    V2Destination.Inbox -> v2InboxHomeSignal++
                    V2Destination.Calendar -> navigator.backStack.add(AppNavRoute.Calendar)
                    V2Destination.Projects -> navigator.backStack.add(AppNavRoute.Projects)
                    V2Destination.Overview -> navigator.backStack.add(AppNavRoute.Overview)
                }
                analyticsTracker.event(
                    AnalyticsEvents.Nav.TAB_SELECTED,
                    mapOf(AnalyticsParams.TAB to dest),
                )
            }

            // Arm-exposure denominator. Fired ONCE per process in BOTH arms — a v2-only emit would
            // leave the arms incomparable (no control baseline to divide by).
            //
            // ensureResolved() is awaited HERE rather than reading navVariant directly, because
            // navVariant seeds from the non-suspending currentArm() (CONTROL until resolution lands).
            // Stamping the denominator from that seed would file a v2 user under variant="control"
            // and then latch shellEventSent, so the record could never be corrected — inflating
            // control and deflating v2, exactly the bias this event exists to rule out. The call
            // short-circuits on the arm SplashViewModel already resolved, so it costs nothing.
            //
            // This is also where the arm is LATCHED: from the first mounted shell onwards the value
            // is frozen for the process, so no later resolution can swap the shell under the user.
            var shellEventSent by remember { mutableStateOf(false) }
            // ReadScope: showShell flips on a v2 tab switch (it counts Calendar), so its read must not
            // sit in the App body. Snapshotted into a val, exactly like the former plain `val` key.
            ReadScope {
            val classicShellShown = showShell
            LaunchedEffect(classicShellShown, showV2Shell) {
                if (!shellEventSent && (classicShellShown || showV2Shell)) {
                    val arm = navResolver.ensureResolved()
                    navVariant = arm
                    armLatched = true
                    shellEventSent = true
                    // Tell the navigator which route to seed when it has to rebuild a stack that holds
                    // no top-level route at all (arriving straight from splash/onboarding). Without it
                    // the navigator falls back to Main, i.e. the classic home screen, and a v2 user who
                    // creates a checklist from onboarding lands in the wrong shell's home.
                    navigator.setDefaultRootRoute(
                        if (arm == NavVariant.V2) AppNavRoute.Inbox else AppNavRoute.Main
                    )
                    // TWO values since 2026-08-04, not three. The third ("unassigned") described a user
                    // Remote Config had not assigned an arm to; the resolver no longer reads Remote
                    // Config at all — ensureResolved() always returns a concrete arm — so that branch
                    // became unreachable and is gone rather than left to imply a population that no
                    // longer exists. Analyses filtering on variant="unassigned" will now find nothing,
                    // which is the truth: everyone is in one of the two shells.
                    analyticsTracker.event(
                        AnalyticsEvents.Nav.SHELL_SHOWN,
                        mapOf(
                            AnalyticsParams.VARIANT to if (arm == NavVariant.V2) "v2" else "control"
                        ),
                    )
                }
            }
            } // end ReadScope

            val shellOnNavigate: (String) -> Unit = { dest ->
                when (dest) {
                    DrawerDestination.Main -> {
                        val mainIdx = navigator.backStack.indexOfFirst { it is AppNavRoute.Main }
                        if (mainIdx >= 0) {
                            while (navigator.backStack.size > mainIdx + 1) {
                                navigator.backStack.removeAt(navigator.backStack.size - 1)
                            }
                        }
                    }
                    DrawerDestination.Today -> navigator.navigateToToday()
                    DrawerDestination.Calendar -> navigator.navigateToCalendar()
                    DrawerDestination.AiChat -> navigator.navigateToAiChat()
                    DrawerDestination.Mcp -> {
                        // Push as a detail screen (back-arrow return). No dedicated AppNavigator
                        // method — mutate the exposed backStack directly with a launchSingleTop
                        // guard, avoiding an interface change + its test-fakes ripple.
                        if (navigator.backStack.lastOrNull() != AppNavRoute.Mcp) {
                            navigator.backStack.add(AppNavRoute.Mcp)
                        }
                    }
                    // The v2 Overview tab and the drawer share this destination; the Overview tab is
                    // the top route only when the tap came from its row.
                    DrawerDestination.Telegram -> openTelegramScreen(
                        if (navigator.backStack.lastOrNull() is AppNavRoute.Overview) {
                            AnalyticsEvents.Telegram.SCREEN_SOURCE_OVERVIEW
                        } else {
                            AnalyticsEvents.Telegram.SCREEN_SOURCE_DRAWER
                        },
                    )
                    DrawerDestination.UpdateFeed -> navigator.navigateToUpdateFeed()
                    DrawerDestination.Settings -> navigator.navigateToSettings()
                }
            }

            // ── Expandable in-place chat dock content (Approach A — morph, NOT slide-on-top) ──
            // The dock lives PER-SCREEN inside each screen's GistiGlassChatDock (so the Haze backdrop
            // blur + per-screen chips + two-pane scoping all work). App.kt only supplies this content
            // slot — it captures the singleton ChatViewModel and all global wiring (recorder, pickers,
            // focusRequester) declared above. The screen passes its own (expanded, onExpand, onCollapse)
            // so a tablet two-pane never shares a draggable state across panes (it's just a Boolean).
            // The banner must not promise more than the chat can do: it names the OPEN LIST when
            // there is one, otherwise the SCREEN the dock is anchored to. `null` (the generic
            // placeholder) stays the control-arm answer, since chatSurface is Unknown there.
            val chatContextInbox = stringResource(Res.string.chat_dock_context_inbox)
            val chatContextToday = stringResource(Res.string.chat_dock_context_today)
            val chatContextProjects = stringResource(Res.string.chat_dock_context_projects)
            val chatContextOverview = stringResource(Res.string.chat_dock_context_overview)
            // Derived and read only inside chatDockContent (PERF note at currentTopRoute): chatSurface
            // changes on every tab switch. Keyed on the resolved strings so a locale change rebuilds it.
            val resolvedContextLabel by remember(
                chatDockAskAboutFmt, chatContextInbox, chatContextToday, chatContextProjects, chatContextOverview,
            ) {
                derivedStateOf {
                    chatSheetContextLabel?.let { name ->
                        chatDockAskAboutFmt.replace("%1\$s", name)
                    } ?: when (chatSurface) {
                        ChatSurface.Inbox -> chatContextInbox
                        ChatSurface.Agenda -> chatContextToday
                        ChatSurface.Projects -> chatContextProjects
                        ChatSurface.Overview -> chatContextOverview
                        // Unknown / ChecklistDetail-without-a-label → the generic placeholder, as today.
                        ChatSurface.Unknown, ChatSurface.ChecklistDetail -> null
                    }
                }
            }
            // Derived states, read ONLY inside chatDockContent below (its own scope), never here.
            val lastAssistantMessageState = remember {
                derivedStateOf { chatUiStateHolder.value.messages.lastOrNull { it.role == ChatRole.Assistant } }
            }
            // hasLastAnswer drives the expanded answer-frame vs empty-greeting switch (order mirrors
            // the lastAnswerContent when-branches: pending choice / typing / last assistant bubble).
            val hasLastAnswerState = remember {
                derivedStateOf {
                    chatUiStateHolder.value.pendingChoice != null ||
                        chatUiStateHolder.value.isProcessing ||
                        lastAssistantMessageState.value != null
                }
            }

            val chatDockContent: @Composable (AnchoredDraggableState<DockAnchor>, String, Dp, @Composable () -> Unit, ChatDockItemCreateOverride?, () -> Unit) -> Unit =
                { dockState, peekPlaceholder, dockAvailableDp, chips, itemCreateOverride, onOpenFull ->
                    val lastAssistantMessage = lastAssistantMessageState.value
                    val hasLastAnswer = hasLastAnswerState.value
                    GistiExpandableDockContent(
                        state = dockState,
                        // Item-create mode hides the chat answer/greeting frame (it shows the item-create
                        // chips in the empty-state slot instead) and keeps the dock pinned open for rapid
                        // multi-add. Default (null override) → unchanged AI-chat behaviour.
                        hasLastAnswer = if (itemCreateOverride != null) false else hasLastAnswer,
                        // Answer cap height from the host (status bar → keyboard top); Unspecified = no kb.
                        dockAvailableDp = dockAvailableDp,
                        // ↗ (and drag-up over-scroll at Expanded) → open the in-place FULL overlay
                        // (the per-screen third "floor"), NOT a navigation to the full chat route.
                        onExpandFull = onOpenFull,
                        onHelpClick = { chatPanelHelpSheetOpen = true },
                        contextLabel = resolvedContextLabel,
                        // Chips hosted INSIDE the morph. Chat: the contextual peek chips (fade as the dock
                        // expands). Item-create: the reminder/property chips render in this SAME row (not in
                        // the answer frame) and are PINNED (chipsPinned below) so they stay visible with the
                        // keyboard up AND the create⇄chat peek is the same height → Back swaps the chip
                        // content in place with no shrink/grow.
                        // While the out-of-credits banner is up the prompt chips go: each would only
                        // prefill a turn the wallet cannot pay for (DESIGN_SPEC 2026-11-26 §5).
                        chipsContent = if (itemCreateOverride != null) {
                            { itemCreateOverride.chips() }
                        } else if (chatUiState.outOfCredits != null) {
                            null
                        } else {
                            chips
                        },
                        chipsPinned = itemCreateOverride != null,
                        // Focused by the morph when the dock settles to Expanded (raise the keyboard).
                        inputFocusRequester = chatInputFocusRequester,
                        // On blur (keyboard dismissed) the dock collapses to Peek only when blank.
                        inputBlank = chatUiState.inputText.isBlank(),
                        // Keep the dock open while the answer frame has content (in-flight turn /
                        // pending choice / last answer). Sending disables+blurs the input (the old
                        // auto-collapse trigger); without this the dock slammed shut to Peek mid-turn
                        // and hid the ChatTypingIndicator + answer. Grabber drag-down still collapses.
                        // A hold-to-record disables+blurs the input the same way, so recording and
                        // transcription hold the dock too (see chatDockKeepExpanded) — in the v2
                        // shell that collapse unmounted the dock under the recording overlay.
                        // Chat-only, like the row's own isRecording / isTranscribing below.
                        keepExpanded = chatDockKeepExpanded(
                            itemCreateActive = itemCreateOverride != null,
                            hasLastAnswer = hasLastAnswer,
                            isRecording = itemCreateOverride == null && chatUiState.isRecording,
                            isTranscribing = itemCreateOverride == null && chatUiState.isTranscribing,
                        ),
                        // A pending choice block (prompt + chips + escape) is taller than a one-line
                        // answer; raise the frame cap so its escape/cancel chip isn't clipped.
                        // D2 adds typed object rows inside the bubble (item + list + time), so a
                        // question that carries them needs more room again. Safe: the dock clamps
                        // this against the real available space (GistiExpandableDockContent's
                        // `effectiveAnswerMax`), so a keyboard-up dock just scrolls.
                        answerMaxHeight = when {
                            chatUiState.pendingChoice?.hasObjectRows == true -> 440.dp
                            chatUiState.pendingChoice != null -> 360.dp
                            else -> 210.dp
                        },
                        // Item-create shows only a short chip row — wrap it (min 0) so there's no empty
                        // gap between the chips and the pinned input; chat keeps the 125dp comfortable
                        // body. INSTANT (not animated): animating this min height sweeps panelFullPx every
                        // frame during the open animation → updateAnchors churns → the AnchoredDraggable
                        // resettles to Peek → the dock collapses → item-create exits (the "morph plays then
                        // snaps back to chat" bug). The dock's own expand animation already masks the jump.
                        answerMinHeight = if (itemCreateOverride != null) 0.dp else 125.dp,
                        lastAnswerContent = {
                            // Fixed-height frame: scroll a long answer inside instead of growing the
                            // dock. Priority mirrors ChatContent so the SAME confirm cards render here.
                            //
                            // The anchor depends on WHAT the frame holds:
                            //  - A QUESTION (non-blank prompt) → anchor TOP. Its object rows and the
                            //    question itself sit above the chips, so bottom-anchoring scrolls the
                            //    subject out of the cap and leaves bare chips — "cancel WHAT?", which
                            //    is the exact defect the object rows exist to fix.
                            //  - Everything else (a plain answer, or the D1 post-action offer whose
                            //    prompt is blank and whose result bubble renders inside this frame)
                            //    → anchor BOTTOM: the newest content and the input are what matter.
                            // Keyed on maxValue so it re-anchors as content grows (new message /
                            // streaming) and on first show / expand.
                            val answerScroll = rememberScrollState()
                            val anchorTop = chatUiState.pendingChoice?.choice?.prompt?.isNotBlank() == true
                            LaunchedEffect(answerScroll.maxValue, anchorTop) {
                                if (anchorTop) {
                                    answerScroll.animateScrollTo(0)
                                } else {
                                    answerScroll.animateScrollTo(answerScroll.maxValue)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(answerScroll)
                                    .padding(
                                        horizontal = AppDimens.ScreenPaddingHorizontal,
                                        vertical = AppDimens.SpacingMd,
                                    ),
                            ) {
                                when {
                                    chatUiState.pendingChoice != null -> {
                                        // A BLANK prompt means the outcome was already said in its own
                                        // assistant message (D1 post-action chips: Undo / move-to-list).
                                        // The full-screen chat shows both — message in the list, chips
                                        // under it — but this peek frame renders ONE branch, so the chips
                                        // arrived context-free: "Undo" WHAT? Render the message above them.
                                        // B pass 2: the chips render INSIDE that message's bubble
                                        // (attachedActions), one turn — the same as the full chat.
                                        val pendingNow = chatUiState.pendingChoice!!
                                        val choicePrompt = pendingNow.choice.prompt
                                        val attachToReply = choicePrompt.isBlank() && lastAssistantMessage != null
                                        if (attachToReply && lastAssistantMessage != null) {
                                            ChatMessageBubble(
                                                message = lastAssistantMessage,
                                                onFeedbackClick = { msg ->
                                                    chatViewModel.sendIntent(ChatScreenIntent.OnFeedbackOpen(msg))
                                                },
                                                onThumbUpClick = { msg ->
                                                    chatViewModel.sendIntent(ChatScreenIntent.OnThumbUpClick(msg))
                                                },
                                                onOpenChecklist = lastAssistantMessage.linkedChecklistId?.let { id ->
                                                    {
                                                        chatSheetOpen = false
                                                        navigator.navigateToChecklistDetail(id)
                                                    }
                                                },
                                                onRetry = lastAssistantMessage.retryText?.let { text ->
                                                    { chatViewModel.sendIntent(ChatScreenIntent.OnRetryClick(text)) }
                                                },
                                                showAvatar = true,
                                                attachedActions = {
                                                    AttachedChoiceActions(
                                                        pending = pendingNow,
                                                        onSelect = { id -> chatViewModel.sendIntent(ChatScreenIntent.OnChoiceSelected(id)) },
                                                        onEditChange = { chatViewModel.sendIntent(ChatScreenIntent.OnChoiceEditChange(it)) },
                                                        onEditConfirm = { chatViewModel.sendIntent(ChatScreenIntent.OnChoiceEditConfirmed) },
                                                    )
                                                },
                                            )
                                        } else {
                                            AiChoiceResponse(
                                                pending = pendingNow,
                                                onSelect = { id -> chatViewModel.sendIntent(ChatScreenIntent.OnChoiceSelected(id)) },
                                                onEditChange = { chatViewModel.sendIntent(ChatScreenIntent.OnChoiceEditChange(it)) },
                                                onEditConfirm = { chatViewModel.sendIntent(ChatScreenIntent.OnChoiceEditConfirmed) },
                                                // The dock: fewer preview rows fit under the frame cap.
                                                compact = true,
                                                onMemoryToggle = { enabled ->
                                                    chatViewModel.sendIntent(ChatScreenIntent.OnChoiceMemoryToggle(enabled))
                                                },
                                            )
                                        }
                                    }
                                    chatUiState.isProcessing -> {
                                        ChatTypingIndicator()
                                    }
                                    lastAssistantMessage != null -> {
                                        ChatMessageBubble(
                                            message = lastAssistantMessage,
                                            onFeedbackClick = { msg ->
                                                chatViewModel.sendIntent(ChatScreenIntent.OnFeedbackOpen(msg))
                                            },
                                            onThumbUpClick = { msg ->
                                                chatViewModel.sendIntent(ChatScreenIntent.OnThumbUpClick(msg))
                                            },
                                            onAskAiFallback = lastAssistantMessage.askAiForText?.let { text ->
                                                { chatViewModel.sendIntent(ChatScreenIntent.OnAskAiFallback(text)) }
                                            },
                                            onOpenChecklist = lastAssistantMessage.linkedChecklistId?.let { id ->
                                                {
                                                    chatSheetOpen = false
                                                    navigator.navigateToChecklistDetail(id)
                                                }
                                            },
                                            onRetry = lastAssistantMessage.retryText?.let { text ->
                                                { chatViewModel.sendIntent(ChatScreenIntent.OnRetryClick(text)) }
                                            },
                                            showAvatar = true,
                                        )
                                    }
                                }
                            }
                        },
                        emptyStateContent = {
                            // Chat: the greeting. Item-create: EMPTY — the reminder/property chips moved to
                            // the pinned peek-chip row (chipsContent) so the create⇄chat peek is the SAME
                            // height (a chip row is always present) and Back swaps the chips in place with no
                            // shrink/grow. The answer frame just stays empty (height 0 via answerMinHeight=0)
                            // in item-create.
                            if (itemCreateOverride == null) {
                                // Localized greeting + a prompt-chip row whose taps PREFILL the dock
                                // composer (OnPrefillInput) — never send. The peek chips fade on
                                // expand, so there is no double row.
                                ChatEmptyState(
                                    compact = true,
                                    onPrefill = { chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(it)) },
                                    modifier = Modifier.padding(vertical = AppDimens.SpacingMd),
                                )
                            }
                        },
                        inputContent = { onInputFocusChanged ->
                            // ── Unified input node (chat ⇄ item-create) ──────────────────────────────
                            // ONE ChatInputRow node spans BOTH modes (mode-derived props) so the field
                            // is the SAME composable across the morph: when the dock switches into
                            // item-create the row's help/attach buttons animate OUT in place (their
                            // AnimatedVisibility runs only because the node persists) — a smooth morph of
                            // the chat input INTO the create input, not a hard swap of two separate nodes.
                            // A single shared focusRequester also stays on ONE field (no two-field focus
                            // tug-of-war that would drop the keyboard mid-transition).
                            // The input is rendered unless a CHAT choice block is pending (then chips are
                            // the only interaction); item-create never has a pending choice.
                            val ic = itemCreateOverride
                            // Force-focus when ENTERING item-create from an ALREADY-Expanded chat dock:
                            // the dock's targetValue doesn't change, so its targetValue-driven auto-focus
                            // never fires and the keyboard would drop on the prop change. Keyed on the
                            // mode transition so it runs once per entry (and never on exit).
                            LaunchedEffect(ic != null) {
                                if (ic != null) runCatching { chatInputFocusRequester.requestFocus() }
                            }
                            // A pending QUESTION hides the input (chips are the only interaction).
                            // A post-action offer (Undo / move) is not a question and has no escape
                            // chip — hiding the input there trapped the dock: the offer stayed up and
                            // only Back got out, collapsing the chat. Keep typing enabled for it.
                            val dockInputVisible = ic != null ||
                                chatUiState.pendingChoice == null ||
                                chatUiState.pendingChoice!!.isPostAction
                            // The out-of-credits banner stays above a question's chips too (the input
                            // is hidden then), but never in item-create — that mode spends no credits.
                            val dockBannerState = if (ic == null) chatUiState.outOfCredits else null
                            if (dockInputVisible || dockBannerState != null) {
                              Column {
                                // Out-of-credits notice (DESIGN_SPEC 2026-11-26 §6): first child of the
                                // input slot, above the attachment strip. Inside inputContent so the
                                // dock's own onSizeChanged measures it; the slot has no horizontal
                                // padding of its own (the strip and the row pad themselves) → default gutter.
                                OutOfCreditsBanner(
                                    state = dockBannerState,
                                    nudgeKey = dockOutOfCreditsNudge,
                                    onCtaClick = {
                                        chatUiState.outOfCredits?.ctaIntent()?.let { chatViewModel.sendIntent(it) }
                                    },
                                    contentPadding = OutOfCreditsBannerDefaults.contentPadding(inputBelow = dockInputVisible),
                                )
                                if (dockInputVisible) {
                                // Pending-attachment preview strip ABOVE the input, in both modes:
                                // item-create shows its staged files; chat shows the files picked via
                                // the "+" pill / attach sheet (same strip as the full-screen ChatScreen),
                                // so a picked file is visible before Send. The strip collapses to zero
                                // height when empty. ChatInputRow stays the same node right after this
                                // if/else group, so the chat ⇄ item-create morph and focus are untouched.
                                if (ic != null) {
                                    ic.attachmentStrip()
                                } else {
                                    ChatAttachmentChipStrip(
                                        attachments = chatUiState.pendingAttachments,
                                        onRemove = { chatViewModel.sendIntent(ChatScreenIntent.OnRemoveAttachment(it)) },
                                    )
                                }
                                ChatInputRow(
                                    text = ic?.text ?: chatUiState.inputText,
                                    onTextChange = ic?.onTextChange
                                        ?: { chatViewModel.sendIntent(ChatScreenIntent.OnInputChange(it)) },
                                    onSend = ic?.onSend
                                        ?: { chatViewModel.sendIntent(ChatScreenIntent.OnSendClick) },
                                    // Item-create opens ITS picker (files staged on the new item); chat
                                    // opens the chat attachment sheet.
                                    onAttachFileClick = ic?.onAttachClick ?: { chatSheetAttachmentSheet = true },
                                    // BUG #1 FIX: send OnVoiceRecordingStarted (flips isRecording) like
                                    // the full ChatScreen does, then start the recorder — this gesture
                                    // is its only start() caller.
                                    // The OLD inline panel only called sheetAudioRecorder.start() with NO
                                    // intent, so isRecording never flipped and the press-hold mic was a
                                    // no-op in the dock. Now the SAME press-hold works in the peek.
                                    // (In item-create the mic/attach are hidden and Send replaces them, so
                                    // these chat handlers are simply never reached there.)
                                    onVoiceRecordingStarted = startSheetVoicePress,
                                    onVoiceRecordingStopped = { endSheetVoicePress(false) },
                                    onVoiceRecordingCancelled = { endSheetVoicePress(true) },
                                    onHelpClick = { chatPanelHelpSheetOpen = true },
                                    // Item-create now supports attachments: drive the placeholder hint
                                    // from the staged-files flag; chat keeps its own pending-attachment flag.
                                    hasAttachments = if (ic != null) ic.hasAttachments else chatUiState.pendingAttachments.isNotEmpty(),
                                    isEnabled = ic != null || !chatUiState.isProcessing,
                                    canSend = ic?.canSend ?: chatUiState.canSend,
                                    isRecording = ic == null && chatUiState.isRecording,
                                    isTranscribing = ic == null && chatUiState.isTranscribing,
                                    onDragCancelChanged = { chatSheetDragCancel = it },
                                    focusRequester = chatInputFocusRequester,
                                    // Report focus to the morph: focus → expand + lock the dock open
                                    // while the keyboard is up; blur → release (collapse if blank).
                                    onFocusChanged = onInputFocusChanged,
                                    // Contextual peek placeholder — "I want to…" (item-create) /
                                    // "Ask Gisti…" / "Ask about <name>…" (chat) — supplied per-screen.
                                    placeholderOverride = peekPlaceholder,
                                    // Drives the in-row help/attach morph: true → stripped Send-only row.
                                    simpleSendOnly = ic != null,
                                    // Item-create keeps the attach button visible (help + mic stay hidden)
                                    // so files can be staged on the new item.
                                    attachVisibleInSimpleMode = ic != null,
                                    // Same call entry as the home pill; the row hides it in item-create.
                                    onCallClick = startVoiceCallFromChat,
                                )
                                }
                              }
                            }
                        },
                        recordingOverlay = {
                            ChatRecordingOverlay(
                                isRecording = chatUiState.isRecording,
                                durationMs = chatSheetRecordingMs,
                                isDragCancel = chatSheetDragCancel,
                            )
                        },
                    )
                }

            // ── The v2 chat page (design refresh 2026-12-24 §3): the whole conversation over the current
            // screen, hosted by V2ChatDockOverlay. The body is ChatContent — the same one the chat route
            // renders — fed by the singleton ChatViewModel and the dock's recorder and pickers. The
            // half-height dock below (chatDockContent / chatFullContent) stays for the control arm.
            val v2ChatStartActions = ChatStartActions(
                onRemind = { onQuickAction(GistiQuickAction.REMIND) },
                onNewList = { navigator.navigateToCreateChecklistScreen() },
                // The one row that follows the SCREEN: the Inbox is what it sorts.
                onTriageInbox = { onQuickAction(GistiQuickAction.TRIAGE_INBOX) }
                    .takeIf { chatSurface == ChatSurface.Inbox },
            )
            val v2ChatPageFocusRequester = remember { FocusRequester() }
            val v2ChatPage: @Composable (() -> Unit, Modifier) -> Unit = { onClose, headerDrag ->
                // Once per opening, in the frame the page starts to rise: page and keyboard are one
                // movement. A question hides the field, then there is nothing to focus.
                LaunchedEffect(Unit) {
                    if (v2ChatRaiseKeyboard && (chatUiState.pendingChoice?.isPostAction != false)) {
                        runCatching { v2ChatPageFocusRequester.requestFocus() }
                            .onFailure { logger.warning("AiChat", "composer focus on open failed: ${it.message}") }
                    }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    ChatHeader(
                        navigation = ChatHeaderNavigation.Collapse,
                        onNavigationClick = onClose,
                        creditBalance = chatUiState.knownCredits,
                        onSettingsClick = { chatViewModel.sendIntent(ChatScreenIntent.OnSettingsClick) },
                        modifier = headerDrag,
                    )
                    ChatContent(
                        state = chatUiState,
                        onIntent = { chatViewModel.sendIntent(it) },
                        listState = rememberLazyListState(),
                        recordingDurationMs = chatSheetRecordingMs,
                        isDragCancel = chatSheetDragCancel,
                        onDragCancelChanged = { chatSheetDragCancel = it },
                        onAttachmentSourceSheet = { chatSheetAttachmentSheet = true },
                        // ChatContent sends OnVoiceRecordingStarted itself, so this is
                        // startSheetVoicePress without its first line.
                        onVoiceRecordingStarted = {
                            sheetVoicePressGate.onPressStarted()
                            sheetAudioRecorder.start()
                        },
                        onVoiceRecordingStopped = { endSheetVoicePress(false) },
                        onVoiceRecordingCancelled = { endSheetVoicePress(true) },
                        outOfCreditsNudge = dockOutOfCreditsNudge,
                        onCallClick = startVoiceCallFromChat,
                        inputFocusRequester = v2ChatPageFocusRequester,
                        startActions = v2ChatStartActions,
                        voiceLevel = sheetAudioRecorder.level,
                        // Only a chat bound to one list says so: the mic, the cloud and "Let Gisti
                        // write the list" aim it at that list, and nothing else on the page shows it.
                        // Over a tab the start line already speaks about the day.
                        aboutListName = chatSheetContextLabel.takeIf { chatSheetContextId != null },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }

            // ── FULL chat overlay content (the expanded dock's third "floor") ──────────────────────
            // Rendered by each screen ABOVE its dock (so it covers the top bar) with a per-screen
            // DockFullExpandState. Same singleton ChatViewModel wiring as the dock, but chat-only (no
            // item-create) and with its OWN input focus requester. The full scrollable history reuses
            // ChatMessageList (extracted from ChatScreen) so it matches the full-screen chat exactly.
            val chatFullContent: @Composable (DockFullExpandState, Int) -> Unit = { fullState, dockHeightPx ->
                val fullListState = rememberLazyListState()
                val fullFocusManager = LocalFocusManager.current
                val fullTotalItemCount = chatUiState.messages.size +
                    (if (chatUiState.pendingChoice != null) 1 else 0) +
                    (if (chatUiState.isProcessing && chatUiState.pendingChoice == null) 1 else 0)
                // Clear focus on open AND close so the keyboard never lingers over a hidden input node
                // (the dock input beneath, or the full input after collapse). User taps to type.
                LaunchedEffect(fullState.isOpen) { fullFocusManager.clearFocus() }
                GistiFullChatOverlay(
                    state = fullState,
                    dockStartHeightPx = dockHeightPx,
                    onCollapse = { scope.launch { fullState.close() } },
                    // The overlay grows out of the control arm's dock, so it takes the dock's own fill.
                    containerColor = gistiDockColor(),
                    historyContent = {
                        // ChatBody (not ChatMessageList directly) so the FULL overlay shows the SAME
                        // localized empty-state (greeting + suggestion cards that prefill the composer)
                        // as the full-screen chat while the conversation is empty.
                        ChatBody(
                            state = chatUiState,
                            onIntent = { chatViewModel.sendIntent(it) },
                            listState = fullListState,
                            showTodayDivider = false,
                            totalItemCount = fullTotalItemCount,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                    inputContent = {
                        // Hidden while a pending choice block is shown (chips are the only interaction),
                        // mirroring the full ChatScreen.
                        val fullInputVisible = chatUiState.pendingChoice == null
                        if (fullInputVisible || chatUiState.outOfCredits != null) {
                          Column {
                            // Out-of-credits notice above the attachments and the input (DESIGN_SPEC
                            // 2026-11-26 §6); stays above a question's chips when the input is hidden.
                            OutOfCreditsBanner(
                                state = chatUiState.outOfCredits,
                                nudgeKey = dockOutOfCreditsNudge,
                                onCtaClick = {
                                    chatUiState.outOfCredits?.ctaIntent()?.let { chatViewModel.sendIntent(it) }
                                },
                                contentPadding = OutOfCreditsBannerDefaults.contentPadding(inputBelow = fullInputVisible),
                            )
                            if (fullInputVisible) {
                            // Pending attachments above the input, as in the full-screen ChatScreen.
                            ChatAttachmentChipStrip(
                                attachments = chatUiState.pendingAttachments,
                                onRemove = { chatViewModel.sendIntent(ChatScreenIntent.OnRemoveAttachment(it)) },
                            )
                            ChatInputRow(
                                text = chatUiState.inputText,
                                onTextChange = { chatViewModel.sendIntent(ChatScreenIntent.OnInputChange(it)) },
                                onSend = { chatViewModel.sendIntent(ChatScreenIntent.OnSendClick) },
                                onAttachFileClick = { chatSheetAttachmentSheet = true },
                                onVoiceRecordingStarted = startSheetVoicePress,
                                onVoiceRecordingStopped = { endSheetVoicePress(false) },
                                onVoiceRecordingCancelled = { endSheetVoicePress(true) },
                                onHelpClick = { chatPanelHelpSheetOpen = true },
                                hasAttachments = chatUiState.pendingAttachments.isNotEmpty(),
                                isEnabled = !chatUiState.isProcessing,
                                canSend = chatUiState.canSend,
                                isRecording = chatUiState.isRecording,
                                isTranscribing = chatUiState.isTranscribing,
                                onDragCancelChanged = { chatSheetDragCancel = it },
                                focusRequester = chatFullInputFocusRequester,
                                onCallClick = startVoiceCallFromChat,
                            )
                            }
                          }
                        }
                    },
                    recordingOverlay = {
                        ChatRecordingOverlay(
                            isRecording = chatUiState.isRecording,
                            durationMs = chatSheetRecordingMs,
                            isDragCancel = chatSheetDragCancel,
                        )
                    },
                )
            }

            // Movable (see [rememberShellHostedNav]): every shell branch below renders the SAME NavDisplay,
            // so a size-class change or a rotation keeps the saved state of all screens.
            val exactAlarmPhase by exactAlarmAsk.phase.collectAsStateWithLifecycle()
            val fullScreenAskShown by fullScreenAsk.shown.collectAsStateWithLifecycle()
            val remindersMayBeLate by exactAlarmAsk.mayBeLate.collectAsStateWithLifecycle()
            val renderNav = rememberShellHostedNav { drawerState ->
            CompositionLocalProvider(
                LocalReminderDeliveryHost provides reminderDeliveryHost,
                LocalReminderAskShown provides (exactAlarmPhase == ExactAlarmAsk.Phase.Shown || fullScreenAskShown),
                LocalLateReminderSettings provides (exactAlarmAsk::openSettings).takeIf { remindersMayBeLate },
            ) {
            NavDisplay(
                backStack = navigator.backStack,
                onBack = { navigator.onBack() },
                sceneStrategies = remember(sceneStrategy) { listOf(sceneStrategy) },
                entryProvider = entryProvider {

                    entry<AppNavRoute.Splash> {
                        SplashScreen()
                    }

                    entry<AppNavRoute.WelcomeOnboarding> {
                        WelcomeOnboardingScreen(isCallAvailable = voiceCallAvailable, slots = onboardingPathSlots())
                    }

                    entry<AppNavRoute.Main>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        )
                    ) {
                        var isEditMode by rememberSaveable { mutableStateOf(false) }
                        ApplyEdgeSwipeExclusion(
                            enabled = drawerState != null && drawerState.isClosed && !isEditMode
                        )
                        Box(modifier = Modifier.fillMaxSize()) {
                            MainScreen(
                                drawerState = drawerState,
                                isEditMode = isEditMode,
                                onEditModeChange = { isEditMode = it },
                                // Continuous-drag dock content (MainScreen owns its own drag state).
                                // v2 removes the bottom chat dock everywhere — gated HERE at the call
                                // site rather than at the chatDockContent declaration, so the diff is
                                // two lines and the control arm's slot is provably unchanged. Both
                                // slots are nullable and every dock-dependent branch inside MainScreen
                                // already null-degrades (dockShown / showDock / contentBottomPadding),
                                // so passing null needs no structural edit to the screen.
                                chatDockContent = if (navVariant == NavVariant.V2) null else chatDockContent,
                                // FULL overlay content (MainScreen owns its own per-screen full state).
                                chatFullContent = if (navVariant == NavVariant.V2) null else chatFullContent,
                                // When MainScreen's dock opens/closes → seed the home (null) chat context
                                // + fire the open analytics (chatSheetOpen mirror drives those effects).
                                onChatExpandedChanged = { expandedNow ->
                                    if (expandedNow) onOpenChatSheet(null, null) else chatSheetOpen = false
                                },
                                chatInputBlank = chatInputBlankState.value,
                                routeCollapseSignal = routeCollapseSignal,
                                // Each prompt chip drives its own chat flow (photo/pdf picker,
                                // link/remind prefill, plan-day prefill+send) via the singleton
                                // ChatViewModel + inline dock. See onQuickAction above.
                                onQuickAction = onQuickAction,
                                // v2 only: the dock that used to host these six chips is gone, so the
                                // chips move to their own row and the chat opens over this tab.
                                // null in control leaves that arm's tree untouched.
                                onInlineQuickAction = if (navVariant == NavVariant.V2) {
                                    { action -> openChatForAction(action, "home_chip", null) }
                                } else {
                                    null
                                },
                                // Top-bar "+" and the leading "New list" prompt chip both
                                // route to the manual create screen (CreateChecklistScreen).
                                // From there the user can still pick a template via the
                                // "Choose from template" button. Creation moved to the top of
                                // the screen; the bottom is a clean chat dock.
                                onCreateFromTemplatesClick = { navigator.navigateToCreateChecklistScreen() },
                                // New-user activation hero (empty MainScreen). Typed text + template
                                // chips drive the AI create flow via the inline dock.
                                onActivationGenerate = onActivationGenerate,
                                onActivationChipTapped = onActivationChipTapped,
                                // v2 only (0.dp in control): MainScreen runs contentExtendsBehindNavBar,
                                // so without this the last card slides under the bottom bar and the FAB.
                                extraBottomPadding = v2FabBandPadding,
                                // MainScreen unconditionally SWALLOWS Android BACK whenever the drawer
                                // is closed and the dock collapsed — which in v2 is always true. Left
                                // on, "BACK returns to Inbox" would silently do nothing on the Projects
                                // tab. Control keeps the swallow (true), so its behaviour is unchanged.
                                swallowRootBack = navVariant == NavVariant.CONTROL,
                            )
                        }
                    }

                    entry<AppNavRoute.CreateChecklistRoute.CreateChecklist> { route ->
                        CreateChecklistScreen(
                            editChecklistId = route.editChecklistId,
                            templateId = route.templateId,
                            initialText = route.initialText,
                            // The only production mount of this screen, so this line alone decides
                            // which arm every entry point lands on. `useProjectForm` deliberately
                            // carries NO default: a fail-soft `false` would render the classic form
                            // to v2 users with a green compile and green tests, because the tests
                            // set the flag themselves and thus only cover the gate's reader.
                            useProjectForm = navVariant == NavVariant.V2,
                        )
                    }

                    entry<AppNavRoute.CreateChecklistRoute.Templates>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        )
                    ) {
                        TemplatesScreen(
                            // Reuses the EXISTING "✨ Create with AI" flow (the CREATE_WITH_AI
                            // prompt chip) rather than inventing a second one: same chat dock, same
                            // prefill seed, same Layer-1 CreateChecklist preview on send. A parallel
                            // path would be a second thing to keep in step with the first.
                            //
                            // The search query, when there is one, is appended to that seed so the
                            // user lands on "Create a checklist for <what they just typed>" with
                            // the words they already chose — and still taps Send themselves, which
                            // is what protects the AI-credit budget.
                            onCreateWithAi = { query ->
                                if (navVariant == NavVariant.V2) {
                                    openChatForAction(GistiQuickAction.CREATE_WITH_AI, "templates", query)
                                    return@TemplatesScreen
                                }
                                onQuickAction(GistiQuickAction.CREATE_WITH_AI)
                                if (!query.isNullOrBlank()) {
                                    chatViewModel.sendIntent(
                                        ChatScreenIntent.OnPrefillInput(
                                            quickCreateWithAiPrefill + query
                                        )
                                    )
                                }
                            },
                        )
                    }

                    entry<AppNavRoute.CreateChecklistRoute.TemplatePreview>(
                        metadata = ListDetailSceneStrategy.detailPane()
                    ) { route ->
                        TemplatePreviewScreen(templateId = route.templateId)
                    }

                    // Debug screens — only available in debug builds
                    if (AppBuildConfig.isDebug) {
                        entry<AppNavRoute.Debug> {
                            DebugScreen(
                                onShowCsat = { csatViewModel.sendIntent(CsatIntent.ForceShow) }
                            )
                        }

                        entry<AppNavRoute.StoreScreenshot> {
                            StoreScreenshotScreen()
                        }

                        entry<AppNavRoute.ScreenCatalog> {
                            ScreenCatalogScreen()
                        }

                        entry<AppNavRoute.Onboardings> {
                            OnboardingsScreen()
                        }
                    }

                    entry<AppNavRoute.Analyze> { route ->
                        AnalyzeScreen(
                            checklistId = route.checklistId,
                            fillDefault = route.fillDefault,
                            initialText = route.initialText,
                            autoAnalyze = route.autoAnalyze,
                            // Forwarded, not defaulted: dropping either here is exactly how the v2
                            // source row would land every door on the generic picker and report
                            // every analysis as source-less.
                            initialInputKind = route.initialInputKind,
                            entrySource = route.entrySource,
                            onRequestSignIn = handleSignIn,
                        )
                    }

                    entry<AppNavRoute.AddToChecklistPicker> { route ->
                        AddToChecklistPickerScreen(text = route.text, purpose = route.purpose)
                    }

                    entry<AppNavRoute.AnalyzeResultPreview> {
                        AnalyzeResultPreviewScreen()
                    }

                    entry<AppNavRoute.ChecklistDetail>(
                        metadata = ListDetailSceneStrategy.detailPane()
                    ) { route ->
                        ChecklistDetailScreen(
                            checklistId = route.checklistId,
                            focusItemId = route.focusItemId,
                            openReminder = route.openReminder,
                            // Folder drill-down level (null = checklist root). Each folder open
                            // pushes a new ChecklistDetail entry carrying this; forwarded into the
                            // screen (and its keyed ViewModel) here.
                            currentFolderId = route.currentFolderId,
                            // Called by the screen when its dock opens (seeds context + name + the
                            // mirror for analytics/banner) / closes. The name comes from the screen's
                            // own state (App only knows route.checklistId here).
                            onOpenChatSheet = { checklistId, checklistName ->
                                onOpenChatSheet(checklistId, checklistName)
                            },
                            onChatCollapse = { chatSheetOpen = false },
                            // v2 removes the dock here too (DECISION 2). This also removes the dock's
                            // ChatDockItemCreateOverride fast-add path — replaced by the inline
                            // "+ Add task" row below, NOT dropped: losing fast item entry would be a
                            // regression, not a simplification.
                            chatDockContent = if (navVariant == NavVariant.V2) null else chatDockContent,
                            chatFullContent = if (navVariant == NavVariant.V2) null else chatFullContent,
                            chatInputBlank = chatInputBlankState.value,
                            routeCollapseSignal = routeCollapseSignal,
                            onChecklistQuickAction = { checklistId, checklistName, action ->
                                onChecklistQuickAction(checklistId, checklistName, action)
                            },
                            // v2 only: the Todoist-style inline add row, plus zeroing the item-create
                            // scrim (state.itemCreateMode drives it independently of the dock, so
                            // without this the screen would dim with no dock to justify it).
                            useInlineAddRow = navVariant == NavVariant.V2,
                            // The shell's chat FAB is hidden on detail screens (barVisible = false), so
                            // v2 restores chat access with one top-bar action. null in control = zero
                            // extra actions rendered, i.e. the control top bar is untouched.
                            onOpenChat = if (navVariant == NavVariant.V2) {
                                { checklistId, name -> openChatAboutList("detail_toolbar", true, checklistId, name) }
                            } else {
                                null
                            },
                            onCloudClick = if (navVariant == NavVariant.V2) {
                                { checklistId, name -> openChatAboutList("detail_cloud", false, checklistId, name) }
                            } else {
                                null
                            },
                            // The bottom line's mic and call, the same pair the tabs have. Only the
                            // mic is about this list; the call carries no list context.
                            onMicClick = if (navVariant == NavVariant.V2) {
                                { checklistId, name -> openChatRecording("detail_mic", checklistId, name) }
                            } else {
                                null
                            },
                            onCallClick = if (navVariant == NavVariant.V2 && voiceCallAvailable) {
                                { _, _ ->
                                    voiceCallViewModel.onAction(
                                        VoiceCallAction.Start(surface = VOICE_CALL_SURFACE_DETAIL)
                                    )
                                }
                            } else {
                                null
                            },
                            projectStart = projectStart.takeIf { navVariant == NavVariant.V2 },
                            onAskGisti = askGistiFromCapture.takeIf { navVariant == NavVariant.V2 },
                        )
                    }

                    entry<AppNavRoute.FillDetail>(
                        metadata = ListDetailSceneStrategy.detailPane()
                    ) { route ->
                        FillDetailScreen(fillId = route.fillId)
                    }

                    entry<AppNavRoute.FillsList>(
                        metadata = ListDetailSceneStrategy.detailPane()
                    ) { route ->
                        FillsListScreen(checklistId = route.checklistId)
                    }

                    entry<AppNavRoute.Paywall> { route ->
                        PaywallRoute(sourceOverride = route.source, forceVariant = route.forceVariant)
                    }

                    entry<AppNavRoute.SubscriptionStatus> { route ->
                        SubscriptionStatusScreen(showSuccessMessage = route.showSuccessMessage)
                    }

                    entry<AppNavRoute.ShareChecklist> { route ->
                        ShareScreen(checklistId = route.checklistId)
                    }

                    entry<AppNavRoute.Settings> {
                        SettingsEntry(
                            onBackClick = { navigator.onBack() },
                            // The user switched shells. Re-root immediately rather than waiting for
                            // a restart: the two shells own DIFFERENT stacks (v2 roots at Inbox, v1
                            // at Main), so leaving the old one in place would render a shell whose
                            // routes the other shell's chrome cannot address — and on v2→v1 the
                            // Inbox entry has no place in the v1 drawer at all.
                            //
                            // A root REPLACEMENT, not a push: anything left underneath would be
                            // reachable by BACK into a shell that no longer exists.
                            onNavigationVariantChanged = {
                                val variant = navResolver.currentArm()
                                navVariant = variant
                                // The v2 re-root effect is one-shot per process; without this reset
                                // a v1→v2 switch would leave the stack rooted at Main and the Inbox
                                // tab unreachable until the next cold start.
                                v2RootApplied = false

                                // Write [0] FIRST and only then trim, never clear()+add():
                                // NavDisplay requires a non-empty stack at ALL times, not just at
                                // first composition (same constraint AppNavigatorImpl.replaceStack
                                // works around).
                                navigator.backStack[0] = if (variant == NavVariant.V2) {
                                    AppNavRoute.Inbox
                                } else {
                                    AppNavRoute.Main
                                }
                                while (navigator.backStack.size > 1) {
                                    navigator.backStack.removeAt(navigator.backStack.lastIndex)
                                }
                            },
                            drawerState = drawerState,
                        )
                    }

                    entry<AppNavRoute.UpdateFeed> {
                        UpdateFeedScreen(
                            onBackClick = { navigator.onBack() },
                            drawerState = drawerState,
                        )
                    }

                    entry<AppNavRoute.Mcp> {
                        McpScreen(onBack = { navigator.onBack() })
                    }

                    entry<AppNavRoute.Telegram> { route ->
                        TelegramRoute(
                            source = route.source,
                            onBack = { navigator.onBack() },
                            onSignInClick = handleSignIn,
                        )
                    }

                    entry<AppNavRoute.Today>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        )
                    ) {
                        TodayRoute(
                            drawerState = drawerState,
                            // v2 reaches Today from the Overview tab as a pushed screen: the bottom bar
                            // and FAB hide (Today is not a tab) and the shell passes drawerState = null,
                            // so no hamburger renders either. iOS has no system BACK
                            // (PlatformBackHandler is a no-op there), so without this arrow the user had
                            // no way off the screen at all. The arm gate is REQUIRED, not defensive: in
                            // control, Medium/Expanded also pass drawerState = null (rail / permanent
                            // drawer), so an unconditional onBack would add a back arrow to the control
                            // arm's tablet top bar.
                            onBack = if (navVariant == NavVariant.V2) {
                                { navigator.onBack() }
                            } else {
                                null
                            },
                        )
                    }

                    entry<AppNavRoute.Calendar>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        ) + if (navVariant == NavVariant.V2) {
                            // A v2 tab: fade-through. The classic drawer's Calendar keeps the default.
                            V2TabFadeThroughMetadata
                        } else {
                            emptyMap()
                        }
                    ) {
                        CalendarRoute(
                            drawerState = drawerState,
                            // 0.dp in control — Calendar's inner lists keep their current insets there.
                            // In v2 it is the same band every Compact tab reserves: the AI button's
                            // overhang. There is no per-tab floating "+" left to clear.
                            contentBottomPadding = v2FabBandPadding,
                            // Shares ONE flag with the Inbox dock rather than owning a second: only one
                            // tab is on screen at a time, and two flags would let a dock opened on
                            // Inbox stay latched open behind the Calendar tab.
                            captureDockOpen = v2CreateDockOpen,
                            onCaptureDockDismiss = { v2CreateDockOpen = false },
                            onAskGisti = askGistiFromCapture,
                            openMyDay = openMyDayPage,
                            onMyDayOpened = { openMyDayPage = false },
                            // The inline add-task row replaced the shell's "+" FAB here. Chat first:
                            // both are bottom docks and leaving the chat mounted would stack two of
                            // them on one screen — the mirror of what onOpenChat does to capture.
                            // No analytics here on purpose: TodayViewModel already emits
                            // nav_create_fab_tapped with source = "inline_row" (CalendarRoute's KDoc).
                            onAddTaskRowClick = {
                                v2ChatDockOpen = false
                                v2CreateDockOpen = true
                            },
                            // Selects the empty-state copy. Only this host renders a "+" FAB, so only
                            // here may the text tell the user to add a task — the classic shell's
                            // Calendar and the standalone Today route have no capture affordance and
                            // get the neutral wording.
                            captureEnabled = navVariant == NavVariant.V2,
                            // The plate's "+ Add task". openCapture reports source = "pinned_bar"
                            // itself; the calendar's own empty-day rows stay "inline_row".
                            onPinnedAddClick = openCapture.takeIf { navVariant == NavVariant.V2 },
                            // AI-credits chip = the paywall entry point, v2 ONLY. This entry is the
                            // one v2 tab the CONTROL arm also reaches (the v1 drawer pushes
                            // AppNavRoute.Calendar), so an unconditional chip here would plant a new
                            // paywall door inside the control arm and confound the A/B. Same arm gate,
                            // same reason, as captureEnabled directly above.
                            creditsSource = if (navVariant == NavVariant.V2) {
                                CreditsChipSource.V2_CALENDAR
                            } else {
                                null
                            },
                        )
                    }

                    // ── v2 tab destinations ──────────────────────────────────────────────────
                    // Registered UNCONDITIONALLY, never behind `if (navVariant == V2)`. entryProvider
                    // is rebuilt on every renderNav recomposition, and a rememberSaveable'd back stack
                    // can outlive a process death that lands on the other arm — a route with no
                    // matching entry<> hard-crashes NavDisplay. Registering them is free: in the
                    // control arm neither route is ever pushed.

                    entry<AppNavRoute.Inbox>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        )
                    ) {
                      // The first tab is the Inbox list OR the Home desk (Home Deck, FEATURE_SPEC §6).
                      // HomeTabRoute decides; on platforms without the desk it always shows this Inbox.
                      HomeTabRoute(
                        // The day the item is FOR travels through HomeTabRoute → `captureDay` below;
                        // here the shell only raises its dock.
                        onAddItem = { _ ->
                            v2ChatDockOpen = false
                            v2CreateDockOpen = true
                        },
                        captureDockOpen = v2CreateDockOpen,
                        covered = {
                            v2ChatDockOpen || v2ChatDockClosing || voiceCallState.value != VoiceCallUiState.Closed ||
                                csatState.showBottomSheet || showWidgetInstruction
                        },
                        appSnackbar = snackbarHostState,
                        // Same path as a tap on the Projects tab (pop to the root, push the tab).
                        onOpenProjects = { v2OnNavigate(V2Destination.Projects) },
                        onOpenChat = openChatFromCloud,
                        onTop = v2InboxOnTop,
                        deskCreditsSource = CreditsChipSource.V2_DESK,
                        inbox = { sharedHeader, backReturnsToDesk, captureRequest ->
                        val shellLaunches: ShellLaunchRequests = koinInject()
                        val shellLaunch by shellLaunches.pending.collectAsState()
                        val captureHandoff: CaptureHandoffRepository = koinInject()
                        // No credits chip on the list: its room belongs to the project tabs (owner, 2026-12-27).
                        InboxRoute(
                            handedDraft = (shellLaunch as? ShellLaunch.OpenCapture)?.takeIf { it.text.isNotEmpty() },
                            // The dock shows the text: only now may the kept copy go.
                            onHandedDraftShown = { launch ->
                                shellLaunches.consume(launch)
                                launch.signedInLists?.let { lists ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(getString(Res.string.onboarding_signed_in_lists, lists))
                                    }
                                }
                                scope.launch { captureHandoff.dropShown(logger) }
                            },
                            contentBottomPadding = v2FabBandPadding,
                            // Raised by the plate's "+ Add task", cleared on dismiss. Owned by App so the shell can hide its
                            // remaining chrome while the dock is up (see the shell's captureOpen).
                            createDockOpen = v2CreateDockOpen,
                            onCreateDockDismiss = { v2CreateDockOpen = false },
                            // Same contract as the Calendar tab above: raise the dock, closing the
                            // chat first so two bottom surfaces never share the edge. InboxViewModel
                            // owns the nav_create_fab_tapped emission (source = "pinned_bar").
                            onAddTaskRowClick = {
                                v2ChatDockOpen = false
                                v2CreateDockOpen = true
                            },
                            anchorChecklistId = v2InboxAnchorChecklistId,
                            onAnchorChecklistChanged = { v2InboxAnchorChecklistId = it },
                            // Swallow BACK only while the Inbox IS the top of the stack. On Expanded
                            // this entry is a listPane that stays composed beside a pushed
                            // ChecklistDetail, and a handler registered later than NavDisplay's wins —
                            // so an always-on handler makes BACK dead instead of dismissing the detail
                            // pane. Derived from the SnapshotStateList, so this re-evaluates on push/pop
                            // but recomposes this entry only when the answer flips.
                            // Not while the list was reached from the desk ("N more today", "All tasks
                            // as a list"): BACK must return to the desk there (HomeTabRoute handles it).
                            swallowRootBack = v2InboxOnTop && !backReturnsToDesk,
                            homeSignal = v2InboxHomeSignal,
                            // The Home tab draws one header over the list and the desk; null = the
                            // Inbox draws it. No credits chip here: it is on Overview and in the chat.
                            sharedHeader = sharedHeader,
                            // "+ Add for today / tomorrow" on the desk: the dock arrives with that
                            // day's chip on (HomeTabRoute owns the day; null = no desk add flow).
                            captureRequest = captureRequest,
                            projectStart = projectStart,
                            onAskGisti = askGistiFromCapture,
                            onAddWidget = addTodayWidget.takeIf { homeViewHolder.deskSupported },
                        )
                        },
                      )
                    }

                    entry<AppNavRoute.Projects>(
                        metadata = ListDetailSceneStrategy.listPane(
                            detailPlaceholder = { EmptyDetailPlaceholder() }
                        ) + V2TabFadeThroughMetadata
                    ) {
                        ProjectsRoute(
                            contentBottomPadding = v2FabBandPadding,
                            creditsSource = CreditsChipSource.V2_PROJECTS,
                        )
                    }

                    entry<AppNavRoute.Overview>(metadata = V2TabFadeThroughMetadata) {
                        OverviewScreen(
                            contentBottomPadding = v2FabBandPadding,
                            // Rows that point at a v2 TAB go through the tab router; everything else
                            // (Today / AiChat / Mcp / UpdateFeed / Settings) keeps the v1 router, so
                            // those behave identically in both arms.
                            //
                            // shellOnNavigate cannot serve the tabs here. Its Main branch only POPS
                            // to an existing AppNavRoute.Main and never pushes — and in v2 the stack
                            // while Overview is on screen is always [Inbox, Overview], so Main is
                            // absent and "Home" did nothing at all: no navigation, no message, no
                            // log. Its Calendar branch has the opposite flaw: pushLaunchSingleTop
                            // produced [Inbox, Overview, Calendar], so BACK returned to Overview
                            // instead of Inbox and a stale Overview entry lingered underneath —
                            // reaching Calendar from the bar and from here left different stacks.
                            // v2OnNavigate is pop-to-root-then-push, keeping every tab one entry deep.
                            onNavigate = { dest ->
                                when (dest) {
                                    DrawerDestination.Main -> v2OnNavigate(V2Destination.Projects)
                                    DrawerDestination.Calendar -> v2OnNavigate(V2Destination.Calendar)
                                    else -> shellOnNavigate(dest)
                                }
                            },
                            onRateApp = { csatViewModel.sendIntent(CsatIntent.ForceShow) },
                            onLeaveFeedback = { csatViewModel.sendIntent(CsatIntent.ForceShowFeedback) },
                            versionName = AppBuildConfig.versionName,
                            isGoogleLinked = userData.isGoogleLinked,
                            googleEmail = userData.googleEmail,
                            googleDisplayName = userData.googleDisplayName,
                            onSignInClick = handleSignIn,
                            onSignOutClick = handleSignOut,
                            creditsSource = CreditsChipSource.V2_OVERVIEW,
                        )
                    }

                    entry<AppNavRoute.AiChat> {
                        ChatRoute(
                            drawerState = drawerState,
                            snackbarHostState = snackbarHostState,
                            onBack = { navigator.onBack() },
                            onNavigateToChecklist = { checklistId ->
                                navigator.navigateToChecklistDetail(checklistId)
                            },
                            // Source comes from ChatRoute (the effect's tag, or the credits-chip
                            // constant) — never re-labelled here.
                            onNavigateToPaywall = { source ->
                                navigator.navigateToPaywall(source = source)
                            },
                            // Web guest's out-of-credits banner CTA → the shared sign-in flow.
                            onRequestSignIn = handleSignIn,
                        )
                    }
                }, // end entryProvider
            ) // end NavDisplay
            } // end CompositionLocalProvider(LocalReminderDeliveryHost)
            } // end renderNav lambda

            // Shell hand-offs requested by a feature that cannot reach the shell (today: the
            // onboarding's Chat / Call exits). A sticky request, acted on once a shell is mounted —
            // the request is made in the frame that navigates to main, before this subtree exists.
            val shellLaunchRequests: ShellLaunchRequests = koinInject()
            val pendingShellLaunch by shellLaunchRequests.pending.collectAsState()
            val captureHandoff: CaptureHandoffRepository = koinInject()
            val inboxLists: ChecklistRepository = koinInject()
            val showSignedIn: (Int) -> Unit = { lists ->
                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.onboarding_signed_in_lists, lists)) }
            }
            val v2InboxRootedState = remember(navigator) {
                derivedStateOf { navigator.backStack.any { it is AppNavRoute.Inbox } }
            }
            // Derived: the call's own state changes every second.
            val callOpen = remember(voiceCallState) { derivedStateOf { voiceCallState.value != VoiceCallUiState.Closed } }
            // ReadScope: showShell and currentTopRoute change on a tab switch (PERF note at
            // currentTopRoute). Snapshotted into vals, exactly like the former plain `val` keys.
            ReadScope {
            val launchShowShell = showShell
            val v2InboxRooted = v2InboxRootedState.value
            val launchTopRoute = currentTopRoute
            val launchCovered = v2ChatDockOpen || v2ChatDockClosing || callOpen.value
            LaunchedEffect(pendingShellLaunch, armResolved, showV2Shell, launchShowShell, v2RootApplied, v2InboxRooted, launchTopRoute, launchCovered) {
                val request = pendingShellLaunch ?: return@LaunchedEffect
                // Shell not stable yet: wait for the next key change. In v2 that also means the one-shot
                // Inbox re-root (above) has already happened — before it, the stack is still [Main]
                // and the re-root is about to swap the top route, which closes any dock opened now.
                if (!isShellStableForLaunch(armResolved, launchShowShell, showV2Shell, v2RootApplied, v2InboxRooted)) {
                    return@LaunchedEffect
                }
                when (request) {
                    is ShellLaunch.OpenChat -> {
                        analyticsTracker.event(
                            AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                            mapOf(AnalyticsParams.SOURCE to SHELL_LAUNCH_SOURCE_ONBOARDING),
                        )
                        if (showV2Shell) {
                            // Same as the Ask pill's plain tap (onOpenChat): no checklist context,
                            // capture dock closed, chat dock open.
                            chatSheetContextId = null
                            chatSheetContextLabel = null
                            v2CreateDockOpen = false
                            v2ChatDockOpen = true
                            // Spare THIS route from the route-change dock closer (see v2DockLaunchRoute).
                            v2DockLaunchRoute = launchTopRoute
                        } else {
                            // The classic (v1) shell has no dock: the chat is a screen there.
                            navigator.navigateToAiChat()
                        }
                        chatIntentForOpenChat(request)?.let { chatIntent ->
                            if (chatIntent is ChatScreenIntent.OnPrefillAndSend) {
                                // Same ordering rule as the quick-action chips: seed the screen
                                // context SYNCHRONOUSLY before the send, so the turn carries the
                                // surface the dock opens on instead of racing the dock's own
                                // context effect (which is keyed on the dock opening above).
                                chatViewModel.sendIntent(
                                    ChatScreenIntent.OnSetScreenContext(
                                        checklistId = null,
                                        surface = chatSurfaceFor(navigator.backStack.toList(), navVariant, null),
                                    )
                                )
                            }
                            // Unsent prefill: into the composer, the user confirms it. autoSend: the
                            // user already pressed Send on the requester's screen (onboarding Talk).
                            chatViewModel.sendIntent(chatIntent)
                        }
                    }
                    ShellLaunch.StartVoiceCall ->
                        if (voiceCallAvailable) {
                            voiceCallViewModel.onAction(VoiceCallAction.Start(surface = VOICE_CALL_SURFACE_ONBOARDING))
                        } else {
                            logger.warning("ShellLaunch", "voice call requested while unavailable: ignored")
                        }
                    is ShellLaunch.OpenInbox -> {
                        if (showV2Shell) {
                            homeViewHolder.ensureLoaded()
                            if (request.fromOutside) {
                                v2ChatDockOpen = false
                                v2CreateDockOpen = false
                                v2InboxAnchorChecklistId = null
                                while (navigator.backStack.size > 1 && navigator.backStack.last() !is AppNavRoute.Inbox) {
                                    navigator.backStack.removeAt(navigator.backStack.lastIndex)
                                }
                                v2InboxHomeSignal++
                            }
                            homeViewHolder.openTransientList()
                        } else if (request.fromOutside) {
                            // The classic layout has no Inbox screen: its list is the Inbox.
                            val inbox = inboxLists.observeInbox().first()
                            if (inbox != null) {
                                navigator.navigateToChecklistDetail(inbox.id, clearBackStack = true)
                            } else {
                                logger.warning("ShellLaunch", "no Inbox to open: the home screen stays")
                            }
                        }
                        request.signedInLists?.let(showSignedIn)
                    }
                    ShellLaunch.OpenMyDay ->
                        if (showV2Shell) {
                            // The route-change closer does not run when the Calendar tab is already open.
                            v2ChatDockOpen = false
                            v2CreateDockOpen = false
                            openMyDayPage = true
                            navigator.backStack.showCalendarTab()
                        } else {
                            navigator.navigateToToday()
                        }
                    is ShellLaunch.OpenCapture -> {
                        val step = captureLaunchStep(
                            request = request,
                            showV2Shell = showV2Shell,
                            onInbox = launchTopRoute is AppNavRoute.Inbox,
                            onClassicHome = launchTopRoute is AppNavRoute.Main,
                            covered = launchCovered,
                        )
                        when (step) {
                            CaptureLaunchStep.Wait -> return@LaunchedEffect
                            CaptureLaunchStep.Drop -> logger.info("ShellLaunch", "the task field stays closed: another screen is open")
                            CaptureLaunchStep.ToChat -> {
                                // The classic layout has no task field of its own: the chat's one takes the text, unsent.
                                navigator.navigateToAiChat()
                                chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(request.text))
                                scope.launch { captureHandoff.dropShown(logger) }
                            }
                            CaptureLaunchStep.Open -> {
                                homeViewHolder.ensureLoaded()
                                v2ChatDockOpen = false
                                v2DockLaunchRoute = launchTopRoute
                                if (request.overDesk) {
                                    homeViewHolder.openTransientCapture(dockAlreadyOpen = v2CreateDockOpen)
                                } else {
                                    homeViewHolder.openTransientList()
                                }
                                v2CreateDockOpen = true
                                // With a text it stays pending until the Inbox says the dock shows it.
                                if (request.text.isNotEmpty()) return@LaunchedEffect
                            }
                        }
                        request.signedInLists?.let(showSignedIn)
                    }
                }
                shellLaunchRequests.consume(request)
            }
            } // end ReadScope

            // Shell mount. The v2 branch is checked FIRST and the control branch below is a literal
            // copy of the pre-experiment `if (showShell) { … }` body — no reordering, no added
            // parameters — so `git diff` shows the control arm's chrome is byte-identical.
            when {
                // Hold a bare background for the frame(s) before the arm is known, rather than
                // mounting a shell we may have to swap.
                //
                // The three branches below are three DIFFERENT shells, so moving between them swaps the
                // whole navigation chrome in front of the user (renderNav itself is movable and keeps
                // its screens' state). The latch alone does not prevent that: navVariant seeds from the non-suspending
                // currentArm() (CONTROL until resolution lands) and only freezes once a shell has
                // mounted, so on a path that skips Splash's await — a deep link straight into a tab, a
                // process restart into a saved back stack — frame 1 would mount the control shell and
                // the resolver would then flip it. SplashViewModel resolves before navigating, so the
                // ordinary launch never reaches this branch at all.
                !armResolved && (showShell || showV2Shell) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }

                // ReadScope: v2SelectedTab / v2BarVisible / chatSurface change on a tab switch, so the
                // shell call is the narrowest scope that reads them — the tab switch recomposes the
                // bar's selection here, and renderNav (a stable lambda) is skipped by the shell.
                showV2Shell -> ReadScope { V2NavigationShell(
                    selectedTab = v2SelectedTab,
                    onNavigate = v2OnNavigate,
                    onOpenChatVoice = openChatInVoice,
                    onOpenChatCloud = openChatFromCloud,
                    onStartVoiceCall = startVoiceCall,
                    onAddTask = addTaskToInbox,
                    onOpenChat = {
                        // Tagged "fab" so it stays distinguishable from the detail screen's top-bar
                        // action, which emits the same event with source="detail_toolbar". Two very
                        // different surfaces; collapsing them would hide where chat access actually
                        // survived the dock removal.
                        analyticsTracker.event(
                            AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                            mapOf(AnalyticsParams.SOURCE to "fab"),
                        )
                        // Clear the checklist context FIRST. The FAB only exists on tab screens, so a
                        // chat opened from it is about nothing in particular — but chatSheetContextId
                        // persists after the dock closes, so without this a chat opened from the FAB
                        // right after one opened on a checklist would silently stay anchored to that
                        // checklist and answer "what's missing?" about a list the user left behind.
                        chatSheetContextId = null
                        chatSheetContextLabel = null
                        // Close the capture dock: both are bottom surfaces, and the rail / permanent
                        // drawer keep their chat button visible while it is up, so without this the
                        // two would stack — capture input with the keyboard raised, under the chat's
                        // scrim. The mirror of what onOpenCreate does to the chat.
                        v2CreateDockOpen = false
                        v2ChatRaiseKeyboard = true
                        v2ChatDockOpen = true
                    },
                    onOpenSettings = { navigator.navigateToSettings() },
                    onOpenUpdates = { navigator.navigateToUpdateFeed() },
                    barVisible = v2BarVisible,
                    // The two dock flags, passed as themselves. The shell derives everything it needs
                    // from them: the Compact button's hand-off (chat) and its sink into the bar
                    // (capture), and — on the rail / permanent drawer, where a create button really
                    // would float over its own dock — whether that button renders at all.
                    //
                    // `chatOpen` drops at the START of the dock's exit, not at its end, so the button
                    // grows back while the dock is still fading; the two overlap on the way out as
                    // they already did on the way in.
                    chatOpen = v2ChatDockOpen && !v2ChatDockClosing,
                    captureOpen = v2CreateDockOpen,
                    // The chat, hosted ONCE for every route the shell renders (tabs and pushed detail
                    // screens alike) — that is what makes "the AI button opens chat right here" true
                    // on all of them without a per-screen dock.
                    overlayContent = {
                        V2ChatDockOverlay(
                            visible = v2ChatDockOpen,
                            onDismissRequest = { v2ChatDockOpen = false },
                            pageContent = { onClose, headerDrag -> v2ChatPage(onClose, headerDrag) },
                            // Starts the raised AI button's return in parallel with the dock's fade —
                            // see v2ChatDockClosing. `false` arrives when the user catches the dock
                            // on its way out, and the button leaves again.
                            onClosingChanged = { v2ChatDockClosing = it },
                            // Seeds the chat context + fires ai_chat_opened, the same two things
                            // MainScreen's dock does in the control arm.
                            onExpandedChanged = { expandedNow ->
                                if (expandedNow) {
                                    onOpenChatSheet(chatSheetContextId, chatSheetContextLabel)
                                } else {
                                    chatSheetOpen = false
                                }
                            },
                        )
                    },
                    content = renderNav,
                ) }

                showShell -> AdaptiveNavigationShell(
                    selectedDestination = selectedDestination,
                    onNavigate = shellOnNavigate,
                    onRateApp = { csatViewModel.sendIntent(CsatIntent.ForceShow) },
                    onLeaveFeedback = { csatViewModel.sendIntent(CsatIntent.ForceShowFeedback) },
                    versionName = AppBuildConfig.versionName,
                    isGoogleLinked = userData.isGoogleLinked,
                    googleEmail = userData.googleEmail,
                    googleDisplayName = userData.googleDisplayName,
                    onSignInClick = handleSignIn,
                    onSignOutClick = handleSignOut,
                    // Disable the drawer's left-edge swipe-to-open while the chat dock is expanded —
                    // that edge gesture was eating the keyboard-dismiss / dock-collapse drags in the
                    // expanded chat. chatSheetOpen mirrors the dock's Expanded state (onChatExpandedChanged).
                    // The hamburger button still opens the drawer; only the edge-swipe is suppressed.
                    drawerGesturesEnabled = !chatSheetOpen,
                    content = renderNav,
                )

                else -> renderNav(null)
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
                // Same Snackbar as the default; only a ready-analysis snackbar may move its action
                // to a new line (long copy / large font).
                snackbar = { data -> AppRootSnackbar(data) },
            )

            // The voice call overlay: LAST in the root Box, outside Nav3, so a call covers every route
            // and survives navigation under it. It draws nothing while closed. Leaving the call for
            // another screen (a card, the paywall, the chat) ends it first; the overlay closes with
            // the effect, so the destination is never drawn under a live call.
            VoiceCallRoute(
                viewModel = voiceCallViewModel,
                onOpenChecklist = { checklistId, callDurationSec ->
                    val id = checklistId.toLongOrNull()
                    if (id == null) {
                        // Ids come from the dispatcher's Long ids; a miss is a bug, logged with a cause.
                        logger.error(
                            "VoiceCall",
                            "action card carries a non-numeric checklist id: $checklistId",
                            IllegalStateException("voice call card id $checklistId"),
                        )
                    } else {
                        navigator.navigateToChecklistDetail(id)
                    }
                    // The call ended from a card: say so on the screen the user lands on.
                    if (callDurationSec != null) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                getString(Res.string.voice_call_snackbar_call_ended, formatCallClock(callDurationSec)),
                            )
                        }
                    }
                },
                onOpenPaywall = { source -> navigator.navigateToPaywall(source = source) },
                // "Ask in chat": the same hand-off as the Ask pill's tap (onOpenChat) — a fresh context,
                // the capture dock closed, the chat dock open.
                onOpenChatSheet = {
                    analyticsTracker.event(
                        AnalyticsEvents.Nav.CHAT_FAB_TAPPED,
                        mapOf(AnalyticsParams.SOURCE to VOICE_CALL_SURFACE_PILL),
                    )
                    chatSheetContextId = null
                    chatSheetContextLabel = null
                    v2CreateDockOpen = false
                    v2ChatRaiseKeyboard = true
                    v2ChatDockOpen = true
                },
            )

            // Pricing, settings and reply language behind the v2 chat page's header. The chat ROUTE
            // hosts the same sheets itself; a route change closes the page, so never both.
            if (v2ChatDockOpen) {
                ReadScope {
                    ChatInfoSheets(
                        state = chatUiState,
                        onIntent = { chatViewModel.sendIntent(it) },
                        onNavigateToPaywall = {
                            navigator.navigateToPaywall(source = ChatScreenSideEffect.NavigateToPaywall.SOURCE_CREDITS_CHIP)
                        },
                    )
                }
            }

            // The expandable chat dock is now rendered PER-SCREEN (inside MainScreen /
            // ChecklistDetailScreen's GistiGlassChatDock) via the `chatDockContent` slot built
            // above — NOT as an app-level slide-on-top overlay. This is Approach A (in-place morph):
            // one surface that expands in place, preserving the Haze backdrop blur. The old
            // AnimatedVisibility slide-on-top panel was removed here, and the composable behind it
            // (`GistiInlineChatPanel`) was deleted from the design system on 2026-08-17 once this
            // comment was its last reference — see the note at the top of GistiInlineChatPanel.kt.
            } // Box

            // Chat attachment source sheet — shown when user taps the clip icon inside the chat sheet
            if (chatSheetAttachmentSheet) {
                ChatAttachmentSourceSheet(
                    onSourceSelected = { source ->
                        chatSheetAttachmentSheet = false
                        chatViewModel.sendIntent(ChatScreenIntent.OnPickAttachment(source))
                    },
                    onDismiss = { chatSheetAttachmentSheet = false },
                    onLink = { chatViewModel.sendIntent(ChatScreenIntent.OnPrefillInput(quickLinkPrefill)) },
                    onNewList = { navigator.navigateToCreateChecklistScreen() },
                )
            }

            // Inline panel "?" help sheet — shown when the banner help icon is tapped
            if (chatPanelHelpSheetOpen) {
                AiChatFeaturesHelpSheet(
                    onDismiss = { chatPanelHelpSheetOpen = false },
                )
            }

            // ── Chat feedback sheet (thumb-down) — hosted at App level ────────────
            // Bug #2: tapping 👎 on an assistant bubble in the COLLAPSED dock sets
            // chatUiState.feedbackTarget, but only the full ChatScreen hosted the
            // ChatFeedbackSheet — so in the dock nothing opened. Hosting it here (a
            // sibling of the other App-level chat sheets) makes "Leave Feedback" work
            // from the dock too, regardless of collapsed/expanded. The full ChatScreen
            // keeps its own host (independent render site) — both read the same singleton
            // ViewModel state, and only one chat surface is on screen at a time, so there
            // is no double-sheet. Mirrors ChatScreen's previousUserQuestion lookup.
            chatFeedbackTarget?.let { target ->
                val previousUserQuestion = remember(chatUiState.messages, target.id) {
                    val idx = chatUiState.messages.indexOfFirst { it.id == target.id }
                    chatUiState.messages
                        .take(idx.coerceAtLeast(0))
                        .lastOrNull { it.role == ChatRole.User }
                        ?.content
                }
                ChatFeedbackSheet(
                    target = target,
                    previousUserQuestion = previousUserQuestion,
                    feedbackText = chatUiState.feedbackText,
                    isSubmitting = chatUiState.isSubmittingFeedback,
                    onTextChange = { chatViewModel.sendIntent(ChatScreenIntent.OnFeedbackTextChange(it)) },
                    onSubmit = { chatViewModel.sendIntent(ChatScreenIntent.OnFeedbackSubmit) },
                    onDismiss = { chatViewModel.sendIntent(ChatScreenIntent.OnFeedbackDismiss) },
                )
            }

            // CSAT survey — global overlay
            if (csatState.showBottomSheet) {
                CsatBottomSheet(
                    state = csatState,
                    onIntent = csatViewModel::sendIntent,
                )
            }

            // Widget instruction overlay — triggered by gisti://widget_instruction deeplink
            if (showWidgetInstruction) {
                AppModalBottomSheet(
                    onDismissRequest = { showWidgetInstruction = false },
                    scrollable = false,
                ) {
                    WidgetInstructionOverlay(
                        onDone = { showWidgetInstruction = false }
                    )
                }
            }

            // ── Activation reminder opt-in (unconditional since 2026-10-14) ──────
            // The ActivationCoordinator (fed by EVERY user create path — AI chat / Analyze / preview
            // / onboarding and the manual + template paths) emits the id of the new user's FIRST
            // checklist. We show a one-time "remind me" sheet; the coordinator records the outcome
            // and marks it shown so it never reappears. Singleton coordinator — same instance the
            // create paths emit on.
            val activationCoordinator: ActivationCoordinator = koinInject()
            val checklistRepository: ChecklistRepository = koinInject()
            // The whole TARGET is saveable, not just the checklist id: after process death the
            // coordinator's in-memory pending target is gone, and falling back to "the checklist" would
            // put a task's reminder on the whole Inbox list. Restored into the coordinator so the
            // banners stay suppressed under the restored sheet too.
            var activationReminderTarget by rememberSaveable(stateSaver = ReminderTargetSaver) {
                mutableStateOf<ReminderTarget?>(null)
            }
            LaunchedEffect(Unit) {
                activationReminderTarget?.let(activationCoordinator::restoreReminderOptIn)
                activationCoordinator.reminderOptInRequests.collect { checklistId ->
                    activationReminderTarget = activationCoordinator.reminderOptInTarget.value
                        ?: ReminderTarget.Checklist(checklistId)
                    homeHintJournal.mark(HomeOffer.ReminderOptIn)
                }
            }
            ReminderPermissionHost()
            ExactAlarmHost(exactAlarmAsk, snackbarHostState)
            FullScreenAskHost(fullScreenAsk)
            // Selection, permission ask, scheduling, snackbar and the outcome report live in the host.
            ActivationReminderHost(
                target = activationReminderTarget,
                snackbarHostState = snackbarHostState,
                scope = scope,
                onClose = { activationReminderTarget = null },
            )

            // ── Widget promo (retention) ─────────────────────────────────────────
            // Promotes the home-screen widget a DISTINCT beat after the user's SECOND checklist so it
            // never stacks with the post-first-checklist reminder opt-in (ActivationReminderSheet) or
            // its notification-permission ask. Evaluated once per app-open: if widgets are supported,
            // the user already has >= 2 checklists (so they are past the first-checklist moment — the
            // reminder opt-in already had its turn in a prior session), and the device show-once flag
            // is unset, we mark it shown and surface the promo. The render guard ALSO requires the
            // reminder sheet to be absent — a hard guarantee the two never co-render in one frame.
            // The flag is device-global (the widget is a per-device surface, not per-account), stored
            // via WidgetOfferGate (core/datastore), the single owner of the key.
            // The flag is shared with the Home desk's offer (one offer per install, FEATURE_SPEC §10.1).
            val widgetOfferGate: WidgetOfferGate = koinInject()
            val widgetPromoAnalytics: AnalyticsTracker = koinInject()
            var showWidgetPromo by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (!isWidgetSupported()) return@LaunchedEffect
                if (widgetOfferGate.isShown()) return@LaunchedEffect
                // `.projects`, not `.checklists`: the v2 arm auto-creates a system Inbox, which would
                // otherwise push every user over WIDGET_PROMO_MIN_CHECKLISTS one real checklist early
                // — a retention-prompt timing difference between the arms, not a cosmetic one.
                val checklistCount = checklistRepository.projects.first().size
                if (checklistCount < WIDGET_PROMO_MIN_CHECKLISTS) return@LaunchedEffect
                // Never overlap the activation reminder soft-ask (which also drives the notif ask).
                if (activationReminderTarget != null) return@LaunchedEffect
                // Check-and-mark in one step, shared with the desk's first-tick offer: whichever
                // trigger claims first shows; the other never fires (FEATURE_SPEC §10.1).
                // One offer per day on Home. This runs before Home has loaded, so the day is asked for here too;
                // the promo comes back at a later start of the app.
                if (!homeHintJournal.claim(HomeOffer.WidgetOffer)) return@LaunchedEffect
                if (!widgetOfferGate.tryClaim()) return@LaunchedEffect
                widgetPromoAnalytics.event(AnalyticsEvents.Widget.PROMO_SHOWN, WIDGET_PROMO_VARIANT)
                showWidgetPromo = true
            }
            if (showWidgetPromo && activationReminderTarget == null) {
                WidgetPromoSheet(
                    onAddWidget = {
                        scope.launch { widgetPromoAnalytics.event(AnalyticsEvents.Widget.PROMO_ACCEPTED, WIDGET_PROMO_VARIANT) }
                        showWidgetPromo = false
                        // Hand off to the established widget-instruction flow (no programmatic pin API).
                        showWidgetInstruction = true
                    },
                    onSkip = {
                        scope.launch { widgetPromoAnalytics.event(AnalyticsEvents.Widget.PROMO_DISMISSED, WIDGET_PROMO_VARIANT) }
                        showWidgetPromo = false
                    },
                    onDismiss = {
                        scope.launch { widgetPromoAnalytics.event(AnalyticsEvents.Widget.PROMO_DISMISSED, WIDGET_PROMO_VARIANT) }
                        showWidgetPromo = false
                    },
                )
            }

            // In-App Review launcher — side-effect composable, no UI
            InAppReviewLauncher(
                requests = csatViewModel.reviewRequests,
                onComplete = { outcome -> csatViewModel.sendIntent(CsatIntent.ReviewComplete(outcome)) },
            )

            // In-App Update launcher — side-effect composable, no UI. Android-only (no-op on
            // web/iOS): checks Google Play on cold start + resume and shows the restart snackbar
            // through the shared snackbarHostState when a flexible update has downloaded.
            AppUpdateLauncher(snackbarHostState = snackbarHostState)
            } // AppLocaleEnvironment
        } // AppTheme
    }
}

/**
 * Whether a pending [ShellLaunch] may be acted on now. The arm must be resolved and a shell mounted;
 * the v2 shell must also have applied its one-shot Inbox re-root, with the Inbox in the stack —
 * before that, onboarding's `navigateToMainScreen(clearBackStack = true)` leaves `[Main]` and the
 * re-root is about to swap the top route, which would close a chat dock opened in that frame.
 */
internal fun isShellStableForLaunch(
    armResolved: Boolean,
    showShell: Boolean,
    showV2Shell: Boolean,
    v2RootApplied: Boolean,
    v2InboxRooted: Boolean,
): Boolean = when {
    !armResolved -> false
    showV2Shell -> v2RootApplied && v2InboxRooted
    else -> showShell
}

/** The action leaves a sentence for the person to finish: the chat opens with the keyboard up. */
internal fun GistiQuickAction.leavesSentenceOpen(): Boolean = when (this) {
    GistiQuickAction.CREATE_WITH_AI, GistiQuickAction.LINK, GistiQuickAction.REMIND -> true
    GistiQuickAction.PHOTO, GistiQuickAction.PDF, GistiQuickAction.PLAN_DAY, GistiQuickAction.TRIAGE_INBOX -> false
}

internal enum class CaptureLaunchStep { Open, Wait, Drop, ToChat }

/**
 * What to do with a request for the task field: a text is never dropped, a field that opens by itself never waits.
 * A text never takes the person out of where they are: not from another screen, and not from the chat or the
 * call over this one ([covered]).
 */
internal fun captureLaunchStep(
    request: ShellLaunch.OpenCapture,
    showV2Shell: Boolean,
    onInbox: Boolean,
    onClassicHome: Boolean = true,
    covered: Boolean = false,
): CaptureLaunchStep = when {
    covered && request.text.isNotEmpty() -> CaptureLaunchStep.Wait
    !showV2Shell -> when {
        request.text.isEmpty() -> CaptureLaunchStep.Drop
        onClassicHome -> CaptureLaunchStep.ToChat
        else -> CaptureLaunchStep.Wait
    }
    onInbox -> CaptureLaunchStep.Open
    request.text.isEmpty() -> CaptureLaunchStep.Drop
    else -> CaptureLaunchStep.Wait
}

/** Left on disk the text comes back once more on the next launch, which is better than losing it. */
private suspend fun CaptureHandoffRepository.dropShown(logger: AppLogger) {
    try {
        drop()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error("ShellLaunch", "dropping the shown text failed: ${e.message}", e)
    }
}

/**
 * The chat intent a [ShellLaunch.OpenChat] hand-off maps to: an unsent prefill, a send through the
 * chat's REGULAR send path ([ChatScreenIntent.OnPrefillAndSend] → `handleSend`: credits, the
 * out-of-credits reply, analytics — no parallel path), or nothing (null prefill = an empty chat).
 */
internal fun chatIntentForOpenChat(launch: ShellLaunch.OpenChat): ChatScreenIntent? {
    val text = launch.prefill ?: return null
    return if (launch.autoSend) ChatScreenIntent.OnPrefillAndSend(text) else ChatScreenIntent.OnPrefillInput(text)
}

// ─── v2 shell route predicates (single definition — they replaced four inline copies) ──────────

/**
 * The five routes the v2 shell treats as tabs.
 *
 * ONE definition on purpose: the same predicate used to be written out inline for
 * `v2AnyTabInStack`, `v2SelectedTab` and `v2BarVisible`, so adding a tab meant remembering three
 * places. Everything below reads this.
 */
private fun isV2TabRoute(key: Any?): Boolean =
    key is AppNavRoute.Inbox || key is AppNavRoute.Calendar ||
        key is AppNavRoute.Projects || key is AppNavRoute.Main ||
        key is AppNavRoute.Overview

/**
 * Suspends until a shell root is on the back stack. Whatever arrives from outside (a link, a launcher tap)
 * waits for it before it navigates: splash and onboarding end in a `replaceStack` that wipes a route pushed
 * earlier.
 */
internal suspend fun AppNavigator.awaitAppShell() {
    snapshotFlow { backStack.any(::isV2TabRoute) }.first { it }
}

/** [awaitAppShell] for what may also end onboarding: a list from a link, a text from another app. */
internal suspend fun AppNavigator.awaitShellOrOnboarding() {
    snapshotFlow { backStack.any { isV2TabRoute(it) || it is AppNavRoute.WelcomeOnboarding } }.first { it }
}

/**
 * Ends onboarding, if it is on screen, for what the person came with from outside. A failed [complete] is
 * logged and does not hold them: the worst of it is the first screen once more on the next launch.
 *
 * A text typed there is not lost: the onboarding itself hands it to the Inbox field once it is gone from the stack.
 *
 * [report] comes after [complete]: a caller cancelled in between (rotation) runs all of this again.
 */
internal suspend fun AppNavigator.leaveOnboarding(report: () -> Unit, complete: suspend () -> Unit, logger: AppLogger) {
    if (backStack.none { it is AppNavRoute.WelcomeOnboarding }) return
    try {
        complete()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error("Onboarding", "completing it for an arrival from outside failed: ${e.message}", e)
    }
    report()
    navigateToMainScreen(clearBackStack = true)
}

/**
 * The [V2Destination] of the tab currently under the stack.
 *
 * findLast, not last: on Expanded two-pane a ChecklistDetail sits on top while Main still renders
 * in the list pane, and the bar must keep pointing at the tab underneath.
 */
private fun v2TabFor(backStack: List<Any?>): String = when (backStack.findLast(::isV2TabRoute)) {
    is AppNavRoute.Calendar -> V2Destination.Calendar
    is AppNavRoute.Projects -> V2Destination.Projects
    // Main is still mapped to the Projects tab: a deep link that re-roots the stack around Main
    // (gallery link, weekly-checklist create) can land here in v2, and leaving it unmatched would
    // highlight "Inbox" while a different screen renders.
    is AppNavRoute.Main -> V2Destination.Projects
    is AppNavRoute.Overview -> V2Destination.Overview
    else -> V2Destination.Inbox
}

// ─── v2 tab transition (Material "fade through") ───────────────────────────────────────────────

/** Outgoing tab fades out first… */
private const val V2_TAB_FADE_OUT_MS = 90

/** …then the incoming tab fades in, starting where the outgoing one ended. */
private const val V2_TAB_FADE_IN_MS = 210

/**
 * Short fade-through for switching between v2 tabs, replacing NavDisplay's default 700 ms
 * crossfade during which BOTH full tab screens are composed and drawn (~50 frames per tap).
 *
 * Attached as entry METADATA to the Calendar / Projects / Overview entries, which is where
 * navigation3-ui 1.2.0 looks (verified in its bytecode): a push and an equal-size replacement
 * (`[Inbox, Calendar] → [Inbox, Projects]`, which `isPop` classifies as a push) take the TARGET
 * scene's [NavDisplay.TransitionKey]; a pop (`[Inbox, Calendar] → [Inbox]`) takes the INITIAL
 * scene's [NavDisplay.PopTransitionKey]. A scene's metadata is its last entry's, so the tab entry
 * covers every tab-to-tab and tab-to-Inbox move. Every other destination keeps the library default,
 * and predictive back is untouched (no PredictivePopTransitionKey).
 */
private val V2TabFadeThroughMetadata: Map<String, Any> =
    NavDisplay.transitionSpec { v2TabFadeThrough() } +
        NavDisplay.popTransitionSpec { v2TabFadeThrough() }

private fun v2TabFadeThrough(): ContentTransform =
    fadeIn(tween(durationMillis = V2_TAB_FADE_IN_MS, delayMillis = V2_TAB_FADE_OUT_MS)) togetherWith
        fadeOut(tween(durationMillis = V2_TAB_FADE_OUT_MS))

/**
 * Runs [content] in its OWN restart scope, so a State read inside it invalidates only that scope and
 * not the caller. App() wraps every read of a back-stack-derived value in this: read directly in the
 * App body, it recomposed the whole root (shell, file pickers, renderNav, entryProvider) on each tab
 * switch.
 */
@Composable
private fun ReadScope(content: @Composable () -> Unit) {
    content()
}

/**
 * WHERE the chat is anchored, derived from state App.kt already reads.
 *
 * DERIVED, NEVER STORED. `chatSheetContextId` is `rememberSaveable` and outlives the dock — that is
 * why the v2 FAB has to null it by hand. A second *saved* context field would inherit that trap; a
 * pure function of (back stack, arm, open checklist) cannot go stale.
 *
 * Takes the arm and the back stack as PARAMETERS rather than reading window/configuration state:
 * `rememberAppWindowSizeClass()` is not free (see the note at its call site), and this must not
 * become a new recomposition source in the baseline arm.
 *
 * Pure and internal so the mapping is unit-testable without a composition.
 */
internal fun chatSurfaceFor(
    backStack: List<Any?>,
    navVariant: NavVariant,
    openChecklistId: Long?,
): ChatSurface = when {
    // An open checklist wins over the tab beneath it: on Expanded two-pane both are on screen.
    openChecklistId != null -> ChatSurface.ChecklistDetail
    navVariant != NavVariant.V2 -> ChatSurface.Unknown
    // A non-tab route (detail / settings / chat) is on top → the tab underneath is not what the
    // user is looking at. Mirrors v2BarVisible's rule, from the same predicate.
    !isV2TabRoute(backStack.lastOrNull()) -> ChatSurface.Unknown
    else -> when (v2TabFor(backStack)) {
        V2Destination.Inbox -> ChatSurface.Inbox
        V2Destination.Calendar -> ChatSurface.Agenda
        V2Destination.Projects -> ChatSurface.Projects
        V2Destination.Overview -> ChatSurface.Overview
        else -> ChatSurface.Unknown
    }
}

/**
 * Minimum checklist count before the widget promo may appear. `>= 2` places it a distinct beat after
 * the post-first-checklist activation reminder, so the two retention prompts never stack.
 */
private const val WIDGET_PROMO_MIN_CHECKLISTS = 2

/** `variant` of this trigger's widget_promo_* events — one funnel with the desk's offer (§10.1). */
private val WIDGET_PROMO_VARIANT: Map<String, Any> =
    mapOf(AnalyticsEvents.Widget.PARAM_VARIANT to AnalyticsEvents.Widget.VARIANT_SECOND_CHECKLIST)

/** Analytics `surface` of a voice call started from the Ask pill (and `source` of "Ask in chat" from it). */
private const val VOICE_CALL_SURFACE_PILL = "pill_call"

/** `voice_call_tapped.surface` for the call button inside the chat composer (dock + full overlay). */
private const val VOICE_CALL_SURFACE_CHAT = "chat_call"

/** `surface` of a call started from a project's bottom line. */
private const val VOICE_CALL_SURFACE_DETAIL = "detail_call"

// `surface` of voice_call_* when the onboarding's Call started it (vs the Ask pill's button).
private const val VOICE_CALL_SURFACE_ONBOARDING = "onboarding"

// `source` of nav_chat_fab_tapped when the onboarding's Chat opened the chat.
private const val SHELL_LAUNCH_SOURCE_ONBOARDING = "onboarding"
