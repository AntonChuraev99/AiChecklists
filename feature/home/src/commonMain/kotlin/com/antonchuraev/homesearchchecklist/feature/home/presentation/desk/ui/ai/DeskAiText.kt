package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiCannotReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFailure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiNoticeKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

// Words of the AI widget. The model writes the tile's label and nothing else; every other word is a resource.

internal val DeskAiAccent.colors: AppTileColors
    get() = when (this) {
        DeskAiAccent.Blue -> AppTilePalette.Blue
        DeskAiAccent.Green -> AppTilePalette.Green
        DeskAiAccent.Peach -> AppTilePalette.Peach
        DeskAiAccent.Lilac -> AppTilePalette.Lilac
        DeskAiAccent.Pink -> AppTilePalette.Pink
        DeskAiAccent.Amber -> AppTilePalette.Amber
        DeskAiAccent.Graphite -> AppTilePalette.Graphite
    }

internal val DeskAiAccent.nameRes: StringResource
    get() = when (this) {
        DeskAiAccent.Blue -> Res.string.desk_ai_color_blue
        DeskAiAccent.Green -> Res.string.desk_ai_color_green
        DeskAiAccent.Peach -> Res.string.desk_ai_color_peach
        DeskAiAccent.Lilac -> Res.string.desk_ai_color_lilac
        DeskAiAccent.Pink -> Res.string.desk_ai_color_pink
        DeskAiAccent.Amber -> Res.string.desk_ai_color_amber
        DeskAiAccent.Graphite -> Res.string.desk_ai_color_graphite
    }

internal val DeskAiObject.nameRes: StringResource
    get() = when (this) {
        DeskAiObject.Calendar -> Res.string.desk_ai_object_calendar
        DeskAiObject.Shelf -> Res.string.desk_ai_object_shelf
        DeskAiObject.Barbell -> Res.string.desk_ai_object_barbell
        DeskAiObject.Basket -> Res.string.desk_ai_object_basket
        DeskAiObject.Roller -> Res.string.desk_ai_object_roller
        DeskAiObject.Plant -> Res.string.desk_ai_object_plant
        DeskAiObject.Jar -> Res.string.desk_ai_object_jar
    }

/** The big answer, longest wording first: "14 books", then "14". */
@Composable
internal fun deskAiPhrase(recipe: DeskAiRecipe, content: DeskAiContent.Ready): List<String> {
    val n = content.number
    val number = n.toString()
    if (content.sourceIsEmpty) return listOf(stringResource(Res.string.desk_ai_none_yet))
    return when (recipe.measure) {
        DeskAiMeasure.Countdown -> when {
            content.isComplete -> listOf(stringResource(Res.string.desk_reminder_done))
            n == 0 -> listOf(stringResource(Res.string.desk_kind_today))
            n < 0 -> listOf(pluralStringResource(Res.plurals.desk_ai_days_ago, abs(n), abs(n)))
            else -> listOf(pluralStringResource(Res.plurals.desk_ai_days, n, n), number)
        }
        DeskAiMeasure.Done -> {
            val goal = content.goal
            when {
                goal != null -> listOf(stringResource(Res.string.desk_progress_of, n, goal))
                n == 0 -> listOf(stringResource(Res.string.desk_ai_none_yet))
                recipe.tileObject == DeskAiObject.Shelf -> listOf(pluralStringResource(Res.plurals.desk_ai_books, n, n), number)
                else -> listOf(stringResource(Res.string.desk_ai_done, n), number)
            }
        }
        DeskAiMeasure.Progress -> {
            val total = content.total ?: n
            listOf(
                if (content.isComplete) {
                    stringResource(Res.string.desk_checklist_all_done, total)
                } else {
                    stringResource(Res.string.desk_progress_of, n, total)
                },
            )
        }
        DeskAiMeasure.Left -> {
            val total = content.total
            when {
                content.isComplete && total != null -> listOf(stringResource(Res.string.desk_checklist_all_done, total))
                content.isComplete -> listOf(stringResource(Res.string.desk_state_all_clear))
                recipe.tileObject == DeskAiObject.Basket -> listOf(stringResource(Res.string.desk_ai_to_buy, n), number)
                else -> listOf(stringResource(Res.string.desk_left, n), number)
            }
        }
        DeskAiMeasure.ActiveDays ->
            if (n == 0) listOf(stringResource(Res.string.desk_ai_none_yet)) else listOf(pluralStringResource(Res.plurals.desk_ai_days, n, n), number)
    }
}

/** "20 credits are back." and only when the server said so. */
@Composable
internal fun deskAiCreditsBack(credits: Int?): String? =
    credits?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.desk_ai_credits_back, it, it) }

internal fun DeskAiCannotReason.titleRes(): StringResource = when (this) {
    DeskAiCannotReason.OutsideData -> Res.string.desk_ai_cannot_outside
    DeskAiCannotReason.NotSupported -> Res.string.desk_ai_cannot_unsupported
    DeskAiCannotReason.Unclear -> Res.string.desk_ai_cannot_unclear
}

internal fun DeskAiCannotReason.lineRes(): StringResource = when (this) {
    DeskAiCannotReason.OutsideData -> Res.string.desk_ai_cannot_outside_line
    DeskAiCannotReason.NotSupported -> Res.string.desk_ai_cannot_unsupported_line
    DeskAiCannotReason.Unclear -> Res.string.desk_ai_cannot_unclear_line
}

/** What the draft reads: an existing list, one Keep will create, or every list. */
@Composable
internal fun DeskAiDraftUi.sourceLine(): String {
    val created = newListName
    val list = listTitle
    return when {
        created != null -> stringResource(Res.string.desk_ai_source_new, created)
        list != null -> stringResource(Res.string.desk_ai_source_list, list)
        tile.content is DeskAiContent.SourceGone -> stringResource(Res.string.desk_tile_gone_unknown)
        else -> stringResource(Res.string.desk_ai_source_all)
    }
}

/** The snackbar line of one [DeskAiNoticeKind]. */
@Composable
internal fun DeskAiNoticeKind.message(): String = when (this) {
    DeskAiNoticeKind.Dropped -> stringResource(Res.string.desk_snack_removed_generic)
    is DeskAiNoticeKind.Cancelled -> deskAiCreditsBack(creditsReturned) ?: stringResource(Res.string.desk_ai_cancelled)
    DeskAiNoticeKind.EditEmpty -> stringResource(Res.string.desk_ai_edit_empty)
    DeskAiNoticeKind.EditNoCredits -> stringResource(Res.string.desk_ai_edit_no_credits)
    is DeskAiNoticeKind.EditCannot -> stringResource(reason.titleRes())
    is DeskAiNoticeKind.EditFailed -> stringResource(
        when (cause) {
            DeskAiFailure.Offline -> Res.string.desk_ai_edit_offline
            DeskAiFailure.Server -> Res.string.desk_ai_edit_failed
            DeskAiFailure.Disabled -> Res.string.desk_ai_disabled_line
        },
    )
}
