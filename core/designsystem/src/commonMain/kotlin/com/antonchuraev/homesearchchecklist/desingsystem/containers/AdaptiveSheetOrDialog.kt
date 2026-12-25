package com.antonchuraev.homesearchchecklist.desingsystem.containers

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass

/**
 * Adaptive modal presentation that chooses the correct container based on screen size:
 * - **Compact** (<600dp): [AppModalBottomSheet] — phone-native, supports swipe-dismiss
 * - **Medium/Expanded** (≥600dp): [AlertDialog] — tablet/desktop native, centered modal
 *
 * On large screens a ModalBottomSheet is an anti-pattern UX: it slides from the bottom of
 * the full viewport rather than from near the triggering element, feels foreign on a
 * side-by-side list-detail layout, and breaks spatial model.
 *
 * @param onDismiss called on swipe-dismiss (Compact) or outside tap (Expanded)
 * @param modifier applied to the sheet/dialog container
 * @param title optional title for the dialog on Expanded screens; not shown on Compact
 *   (ModalBottomSheet doesn't render a title by default)
 * @param scrollable the container scrolls the content when the window is too short for it. Pass false when
 *   the content has a lazy list or keeps buttons pinned under a scrolling part, see [AppModalBottomSheet]
 * @param content body composable rendered inside the sheet or dialog
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSheetOrDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    scrollable: Boolean = true,
    content: @Composable () -> Unit,
) {
    val windowSizeClass = rememberAppWindowSizeClass()
    if (windowSizeClass == AppWindowSizeClass.Compact) {
        AppModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier, scrollable = scrollable, content = content)
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = title,
            text = { SheetBody(scrollable, content = content) },
            // Action buttons are handled inside content composables to preserve existing
            // UX (confirm/cancel/delete rows already exist inside sheet bodies).
            confirmButton = {},
            modifier = modifier,
        )
    }
}
