package com.antonchuraev.homesearchchecklist.notification

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.done
import aichecklists.core.designsystem.generated.resources.due_preset_in_1_hour
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.reminder_full_screen_dismiss
import aichecklists.core.designsystem.generated.resources.reminder_full_screen_label
import aichecklists.core.designsystem.generated.resources.reminder_full_screen_open
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonTonal
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import org.koin.android.ext.android.inject

/**
 * Alarm-style full-screen reminder shown over the lock screen when a per-item reminder with the
 * `reminderFullScreen` opt-in fires. Launched via `setFullScreenIntent` from `ReminderReceiver`;
 * the OS only actually surfaces it full-screen when the screen is locked/off, otherwise the
 * notification degrades to a heads-up.
 *
 * Category is CATEGORY_ALARM (declared in the Play full-screen-intent declaration as the app's
 * permitted core function) — NOT CATEGORY_CALL.
 */
class FullScreenReminderActivity : ComponentActivity() {

    private val logger: AppLogger by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupLockScreenBehavior()

        val target = ReminderTarget.from(intent.extras)
        val stamp = intent.getLongExtra(ReminderNotifications.EXTRA_STAMP, 0L)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val names = intent.getStringArrayExtra(EXTRA_ACTIONS).orEmpty()
        val actions = ReminderAction.entries.filter { it.name in names }

        setContent {
            AppTheme(darkTheme = isSystemInDarkTheme()) {
                FullScreenReminderContent(
                    title = title,
                    text = text,
                    actions = actions,
                    onAction = { action -> target?.let { act(it, action, stamp) } },
                    onOpen = { openChecklist(target) },
                    onDismiss = { dismiss(target) }
                )
            }
        }
    }

    /**
     * Show over the keyguard and wake the screen. `setShowWhenLocked` / `setTurnScreenOn` exist on
     * API 27+; below that fall back to the (deprecated) window flags. Keep-screen-on is applied on
     * all versions so the alarm stays visible until the user acts.
     */
    private fun setupLockScreenBehavior() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        // Ask the keyguard to dismiss so the buttons are directly actionable
        // (requestDismissKeyguard is API 26+; below that the window flags above suffice).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        }
    }

    /**
     * The same tap as on the notification's button, so the same receiver does it, and its answer with the way back
     * is in the shade.
     */
    private fun act(target: ReminderTarget, action: ReminderAction, stamp: Long) {
        sendBroadcast(ReminderActionReceiver.intent(this, target, action, stamp, undo = null))
        finish()
    }

    private fun openChecklist(target: ReminderTarget?) {
        cancelNotification(target)
        if (target != null) {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = ReminderReceiver.ACTION_OPEN_CHECKLIST
                putExtra(ReminderReceiver.EXTRA_NAVIGATE_CHECKLIST_ID, target.checklistId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            runCatching { startActivity(intent) }
                .onFailure { e ->
                    logger.error(TAG, "Failed to open checklist from full-screen reminder", e)
                }
        }
        finish()
    }

    private fun dismiss(target: ReminderTarget?) {
        cancelNotification(target)
        finish()
    }

    private fun cancelNotification(target: ReminderTarget?) {
        if (target != null) getSystemService(NotificationManager::class.java)?.cancel(target.notificationId)
    }

    companion object {
        private const val TAG = "FullScreenReminder"

        private const val EXTRA_TITLE = "fsr_title"
        private const val EXTRA_TEXT = "fsr_text"
        private const val EXTRA_ACTIONS = "fsr_actions"

        /** @param stamp of the notification that brings this screen up: the two share one tap. */
        internal fun createIntent(context: Context, target: ReminderTarget, content: ReminderContent, stamp: Long): Intent =
            Intent(context, FullScreenReminderActivity::class.java).apply {
                putExtras(target.writeTo(Bundle()))
                putExtra(EXTRA_TITLE, content.title)
                putExtra(EXTRA_TEXT, content.text)
                putExtra(EXTRA_ACTIONS, content.actions.map { it.name }.toTypedArray())
                putExtra(ReminderNotifications.EXTRA_STAMP, stamp)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
    }
}

/** 56 dp: pressed half awake, or on the go. */
private val ReminderButtonHeight = 56.dp
private val ReminderMaxWidth = 480.dp
private val ReminderLowHeight = 480.dp

/** What a button keeps free on both sides of its label. */
private val ReminderLabelMargins = AppDimens.SpacingXl * 2

/** What the reminder says in the middle, its buttons at the bottom; what does not fit scrolls. */
@Composable
internal fun FullScreenReminderContent(
    title: String,
    text: String,
    actions: List<ReminderAction>,
    onAction: (ReminderAction) -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val page = Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(AppDimens.SpacingXl)
            if (maxHeight < ReminderLowHeight && maxWidth > maxHeight) {
                // A phone on its side: one below the other they would not fit.
                Row(page, Arrangement.spacedBy(AppDimens.SpacingXl), Alignment.CenterVertically) {
                    ReminderWords(title, text, Modifier.weight(1f))
                    ReminderButtons(actions, onAction, onOpen, onDismiss, Modifier.weight(1f))
                }
            } else {
                Column(page.widthIn(max = ReminderMaxWidth), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                    // Keeps the words in the middle of what the buttons leave.
                    Spacer(Modifier.height(AppDimens.SpacingXs))
                    ReminderWords(title, text, Modifier.fillMaxWidth().padding(vertical = AppDimens.SpacingXl))
                    ReminderButtons(actions, onAction, onOpen, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ReminderWords(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(Res.string.reminder_full_screen_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(AppDimens.SpacingMd))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        if (text.isNotBlank()) {
            Spacer(Modifier.height(AppDimens.SpacingSm))
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** One filled button: "Done", or "Open" where there is nothing to tick. */
@Composable
private fun ReminderButtons(
    actions: List<ReminderAction>,
    onAction: (ReminderAction) -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canTick = ReminderAction.Done in actions
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)) {
        if (canTick) {
            AppButton(
                text = stringResource(Res.string.done),
                onClick = { onAction(ReminderAction.Done) },
                modifier = Modifier.fillMaxWidth().heightIn(min = ReminderButtonHeight)
            )
        }
        val moves = actions.filter { it == ReminderAction.InAnHour || it == ReminderAction.Tomorrow }
        if (moves.isNotEmpty()) {
            val labels = moves.map {
                stringResource(if (it == ReminderAction.InAnHour) Res.string.due_preset_in_1_hour else Res.string.due_preset_tomorrow)
            }
            ReminderButtonRow(labels) { index, button ->
                AppButtonTonal(text = labels[index], onClick = { onAction(moves[index]) }, modifier = button)
            }
        }
        val labels = listOf(
            stringResource(Res.string.reminder_full_screen_dismiss),
            stringResource(Res.string.reminder_full_screen_open)
        )
        ReminderButtonRow(labels) { index, button ->
            when {
                index == 0 -> AppButtonSecondary(text = labels[index], onClick = onDismiss, modifier = button)
                canTick -> AppButtonSecondary(text = labels[index], onClick = onOpen, modifier = button)
                else -> AppButton(text = labels[index], onClick = onOpen, modifier = button)
            }
        }
    }
}

/**
 * Buttons side by side, or one below the other when a label does not fit half of the width on one line: with a large
 * font a single long word would break in the middle.
 */
@Composable
private fun ReminderButtonRow(labels: List<String>, button: @Composable (index: Int, modifier: Modifier) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val share = (maxWidth - AppDimens.SpacingMd * (labels.size - 1)) / labels.size - ReminderLabelMargins
        val fits = with(LocalDensity.current) { labels.all { measurer.measure(it, style, maxLines = 1).size.width <= share.roundToPx() } }
        if (fits) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)) {
                labels.indices.forEach { button(it, Modifier.weight(1f).heightIn(min = ReminderButtonHeight)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)) {
                labels.indices.forEach { button(it, Modifier.fillMaxWidth().heightIn(min = ReminderButtonHeight)) }
            }
        }
    }
}
