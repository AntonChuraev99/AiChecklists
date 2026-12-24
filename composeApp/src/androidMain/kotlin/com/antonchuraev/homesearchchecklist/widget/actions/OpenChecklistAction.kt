package com.antonchuraev.homesearchchecklist.widget.actions

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetIntents
import org.koin.core.context.GlobalContext

/**
 * ActionCallback to open the main app and navigate to a specific checklist.
 * Used when the user taps the name of a list or a task on a widget; `MainActivity` opens it through `DeskWidgetTap`.
 */
class OpenChecklistAction : ActionCallback {

    companion object {
        val CHECKLIST_ID_KEY = ActionParameters.Key<Long>("checklist_id")

        /** Only when the widget shows a named fill of the list and not its default one. */
        val FILL_ID_KEY = ActionParameters.Key<Long>("fill_id")
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val checklistId = parameters[CHECKLIST_ID_KEY] ?: return

        // Widget-driven return signal. Emitted from this Glance ActionCallback (which starts the
        // Activity directly — no Android-12 receiver trampoline), resolved cold-safe like the toggle.
        //
        // Deliberately IN-session, unlike the widget's WorkManager sync and the reminder receiver:
        // this runs on a user tap and an Activity starts on the next line, so the session it opens
        // is a real one. Marking it out-of-session would suppress the session of an actual entry
        // into the app. Decided 2026-08-18 with the phantom-session fix — do not "harmonise" it
        // with the background emitters without re-reading this.
        runCatching {
            GlobalContext.getOrNull()?.getOrNull<AnalyticsTracker>()?.event(
                AnalyticsEvents.Widget.OPENED,
                mapOf(AnalyticsParams.CHECKLIST_ID to checklistId.toString()),
            )
        }

        context.startActivity(DeskWidgetIntents.openChecklist(context, checklistId, parameters[FILL_ID_KEY]))
    }
}
