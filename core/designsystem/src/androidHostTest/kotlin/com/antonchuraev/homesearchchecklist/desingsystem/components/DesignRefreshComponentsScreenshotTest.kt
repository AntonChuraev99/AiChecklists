package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_dock_mic_description
import aichecklists.core.designsystem.generated.resources.empty_ask_gisti_list
import aichecklists.core.designsystem.generated.resources.empty_first_row
import aichecklists.core.designsystem.generated.resources.empty_have_file
import aichecklists.core.designsystem.generated.resources.empty_have_link
import aichecklists.core.designsystem.generated.resources.empty_have_photo
import aichecklists.core.designsystem.generated.resources.empty_try_1
import aichecklists.core.designsystem.generated.resources.empty_try_3
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.my_day_tab
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_call_description
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_cloud_description
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_label
import aichecklists.core.designsystem.generated.resources.next_task_in_minutes
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.next_task_time_in_minutes
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.AskGistiBar
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.AskGistiBarStyle
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatInputLeading
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatInputRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiChatDock
import com.antonchuraev.homesearchchecklist.desingsystem.illustrations.InboxConvertIllustration
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.github.takahirom.roborazzi.captureRoboImage
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Golden frames for the components of the 2026-12-24 design refresh, on the matrix the SPEC names:
 * 360 light, 360 dark, 320 RU at fontScale 1.3, 412 HI. Texts come from the real resources, so a
 * translation that stops fitting shows up here.
 *
 * Record + inspect:
 *   ./gradlew :core:designsystem:recordRoborazziAndroidHostTest --tests "*DesignRefresh*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignRefreshComponentsScreenshotTest(private val frame: Frame) {

    data class Frame(
        val name: String,
        val widthDp: Int,
        val dark: Boolean,
        val fontScale: Float,
        val locale: Locale,
        val qualifier: String,
    ) {
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = listOf(
            Frame("360_light_en", 360, dark = false, fontScale = 1f, locale = Locale.ENGLISH, qualifier = ""),
            Frame("360_dark_en", 360, dark = true, fontScale = 1f, locale = Locale.ENGLISH, qualifier = ""),
            Frame("320_light_ru_fs13", 320, dark = false, fontScale = 1.3f, locale = Locale("ru", "RU"), qualifier = "ru-rRU-"),
            Frame("412_light_hi", 412, dark = false, fontScale = 1f, locale = Locale("hi", "IN"), qualifier = "hi-rIN-"),
        ).map { arrayOf(it) }
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    private fun shoot(component: String, padding: Dp = 12.dp, content: @Composable () -> Unit) {
        Locale.setDefault(frame.locale)
        RuntimeEnvironment.setQualifiers("${frame.qualifier}w${frame.widthDp}dp-h1200dp")
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = base.density, fontScale = frame.fontScale),
                // Pins the blinking cursor to its static state, so the frame does not depend on the clock.
                LocalReducedMotion provides true,
            ) {
                AppTheme(darkTheme = frame.dark) {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppSurface.ground())
                                .padding(padding),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) { content() }
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage(
            "src/androidHostTest/roborazzi/DesignRefresh.${component}_${frame.name}.png",
        )
    }

    @Test
    fun cloud() = shoot("cloud") {
        listOf(20.dp, 40.dp, 84.dp).forEach { width ->
            // Two lines at 84dp: five 84dp clouds are wider than the narrowest frame.
            GistiCloudMood.entries.chunked(3).forEach { moods ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    moods.forEach { GistiCloud(width = width, mood = it) }
                }
            }
        }
    }

    @Test
    fun tabRow() = shoot("tabRow") {
        val pages = listOf(
            PageTab(stringResource(Res.string.my_day_tab), 4),
            PageTab(stringResource(Res.string.inbox_checklist_name), 12),
            PageTab("Apartment renovation and moving plan", 128),
            PageTab("Groceries", 0),
        )
        AppPageTabRow(pages, selectedIndex = 0, onSelect = {}, contentPadding = PaddingValues(horizontal = 8.dp))
        AppPageTabRow(pages, selectedIndex = 2, onSelect = {}, contentPadding = PaddingValues(horizontal = 8.dp))
        AppPageTabRow(pages.take(2), selectedIndex = 1, onSelect = {}, contentPadding = PaddingValues(horizontal = 8.dp))
    }

    @Test
    fun nextTask() = shoot("nextTask") {
        val title = stringResource(Res.string.empty_try_3)
        val long = "Pick up the dry cleaning before the shop closes on Saturday afternoon"
        NextTaskCardCompact(
            title = title,
            timeText = stringResource(Res.string.next_task_time_in_minutes, "17:00", 40),
            containerColor = GistiColors.projectSolid(2L),
            onClick = {},
            onDone = {},
            doneDescription = stringResource(Res.string.next_task_mark_done, title),
        )
        NextTaskCardCompact(
            title = long,
            timeText = "17:00",
            containerColor = GistiColors.inboxSolid,
            onClick = {},
            onDone = {},
            doneDescription = stringResource(Res.string.next_task_mark_done, long),
        )
        NextTaskCardFull(
            title = title,
            projectName = "Groceries",
            relativeText = stringResource(Res.string.next_task_in_minutes, 40),
            timeText = "17:00",
            containerColor = GistiColors.projectSolid(0L),
            onClick = {},
            onDone = {},
            onLater = {},
        )
        NextTaskCardFull(
            title = long,
            projectName = "Apartment renovation and moving plan",
            relativeText = stringResource(Res.string.next_task_in_minutes, 40),
            timeText = "11:45 PM",
            containerColor = GistiColors.projectSolid(3L),
            onClick = {},
            onDone = {},
            onLater = {},
        )
    }

    @Test
    fun solids() = shoot("solids") {
        (0L..5L).forEach { key ->
            NextTaskCardCompact(
                title = stringResource(Res.string.empty_try_1),
                timeText = "17:00",
                containerColor = GistiColors.projectSolid(key),
                onClick = {},
                onDone = {},
                doneDescription = "",
            )
        }
    }

    @Test
    fun emptySheet() = shoot("emptySheet") {
        FirstRowCard(stringResource(Res.string.empty_first_row), onClick = {})
        Column {
            StartActionRow(Icons.Outlined.PhotoCamera, stringResource(Res.string.empty_have_photo), {}, GroupPosition.First)
            StartActionRow(Icons.Outlined.Description, stringResource(Res.string.empty_have_file), {}, GroupPosition.Middle)
            StartActionRow(
                icon = Icons.Outlined.Link,
                text = stringResource(Res.string.empty_have_link),
                onClick = {},
                position = GroupPosition.Last,
                supporting = stringResource(Res.string.empty_try_1),
            )
        }
        StartActionRow(
            leading = { GistiCloud(width = 28.dp) },
            text = stringResource(Res.string.empty_ask_gisti_list),
            onClick = {},
            position = GroupPosition.Single,
        )
    }

    @Test
    fun askPill() = shoot("askPill", padding = 0.dp) { // full bleed: the pill gets the width it has in the shell
        AppCreditsChip(credits = 0, isPremium = false, onClick = {})
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppSurface.bottomChrome(), AppShapeTokens.SheetTop)
                .padding(12.dp),
        ) {
            AskGistiBar(
                placeholder = stringResource(Res.string.nav_ask_pill_label),
                onClick = {},
                onMicClick = {},
                micContentDescription = stringResource(Res.string.chat_dock_mic_description),
                onCloudClick = {},
                cloudContentDescription = stringResource(Res.string.nav_ask_pill_cloud_description),
                onCallClick = {},
                callContentDescription = stringResource(Res.string.nav_ask_pill_call_description),
                style = AskGistiBarStyle.ChromePill,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppCreditsChip(credits = 80, isPremium = false, onClick = {})
            AppCreditsChip(credits = 300, isPremium = true, onClick = {})
        }
    }

    @Test
    fun projectMarks() = shoot("projectMarks") {
        val cart = "\uD83D\uDED2"
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProjectMark(colorIndex = null, emoji = null, autoKey = 0L) { Text("5") }
            ProjectMark(colorIndex = 6, emoji = null, autoKey = 0L) { Text("12") }
            ProjectMark(colorIndex = 2, emoji = cart, autoKey = 0L)
            ProjectMark(colorIndex = null, emoji = cart, autoKey = 0L)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProjectMark(colorIndex = 7, emoji = null, autoKey = 0L, size = 48.dp)
            ProjectMark(colorIndex = 3, emoji = cart, autoKey = 0L, size = 24.dp)
            ProjectMark(colorIndex = null, emoji = null, autoKey = 4L, size = 24.dp)
            ProjectMark(colorIndex = null, emoji = null, autoKey = 4L, size = 24.dp, showAuto = false)
            ProjectMarkCaption(colorIndex = 6, emoji = null)
            ProjectMarkCaption(colorIndex = 1, emoji = cart)
        }
        val pages = listOf(
            PageTab(stringResource(Res.string.inbox_checklist_name), 12),
            PageTab("Groceries", 5, PageTabMark(colorIndex = 0)),
            PageTab("Lisbon trip", 3, PageTabMark(colorIndex = 4, emoji = "\u2708\uFE0F")),
            PageTab("Work", 2, PageTabMark()),
        )
        AppPageTabRow(pages, selectedIndex = 1, onSelect = {}, contentPadding = PaddingValues(horizontal = 8.dp))
    }

    @Test
    fun segmentedProgress() = shoot("segmentedProgress", padding = 20.dp) {
        val track = MaterialTheme.colorScheme.surfaceContainerHighest
        SegmentedProgress(done = 2, total = 7, color = GistiColors.projectContent(0L, null), trackColor = track, height = 12.dp, gap = 5.dp)
        SegmentedProgress(done = 1, total = 4, color = GistiColors.projectContent(1L, 2), trackColor = track)
        SegmentedProgress(done = 0, total = 2, color = GistiColors.projectContent(3L, null), trackColor = track)
        SegmentedProgress(done = 5, total = 5, color = GistiColors.projectContent(4L, null), trackColor = track)
        SegmentedProgress(done = 37, total = 100, color = GistiColors.projectContent(5L, null), trackColor = track)
        SegmentedProgress(done = 0, total = 0, color = GistiColors.projectContent(5L, null), trackColor = track)
    }

    @Test
    fun cloudInPlace() = shoot("cloudInPlace") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCreditsChip(credits = 0, isPremium = false, onClick = {})
            AppCreditsChip(credits = 80, isPremium = false, onClick = {})
            AppCreditsChip(credits = 300, isPremium = true, onClick = {})
        }
        GistiChatDock(placeholder = stringResource(Res.string.nav_ask_pill_label), onClick = {}, onMicClick = {})
        ChatInputRow(
            text = "",
            onTextChange = {},
            onSend = {},
            onAttachFileClick = {},
            onVoiceRecordingStarted = {},
            onVoiceRecordingStopped = {},
            onVoiceRecordingCancelled = {},
            leading = ChatInputLeading.Credits(balance = 80, onClick = {}),
        )
        InboxConvertIllustration()
        Row(
            modifier = Modifier.background(AppSurface.card()).padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GistiCloud(width = 104.dp, mood = GistiCloudMood.Happy)
            GistiCloud(width = 48.dp, mood = GistiCloudMood.Think)
            GistiCloud(width = 40.dp)
            GistiCloud(width = 24.dp)
        }
    }

    @Test
    fun projectLook() = shoot("projectLook", padding = 0.dp) {
        ProjectLookContent(
            name = stringResource(Res.string.inbox_checklist_name),
            autoKey = 1L,
            colorIndex = 6,
            emoji = ProjectLookEmoji[2],
            onColorChange = {},
            onEmojiChange = {},
        )
    }

    @Test
    fun largeHeader() = shoot("largeHeader", padding = 0.dp) {
        AppLargeHeader(overline = "2026", title = stringResource(Res.string.my_day_tab)) {
            AppCreditsChip(credits = 80, isPremium = false, onClick = {})
        }
        AppLargeHeader(
            overline = "A long overline that has to give way to the actions",
            title = "Apartment renovation and moving plan",
            onTitleClick = {},
            titleTrailing = { Icon(GistiIcons.Check, contentDescription = null, modifier = Modifier.size(24.dp)) },
        ) {
            AppCreditsChip(credits = 300, isPremium = true, onClick = {})
        }
        AppLargeHeader(overline = null, title = stringResource(Res.string.inbox_checklist_name))
    }

    @Test
    fun icons() = shoot("icons") {
        val all = with(GistiIcons) { listOf(Plus, Mic, Call, Send, Check, Close, Stop, Photo, File, Link, Text, Audio) }
        all.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { Icon(it, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}


