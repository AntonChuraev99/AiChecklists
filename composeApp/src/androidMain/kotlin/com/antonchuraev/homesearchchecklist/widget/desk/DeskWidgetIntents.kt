package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.content.Intent
import com.antonchuraev.homesearchchecklist.MainActivity

/**
 * Taps on a launcher widget that open a screen (Today → the Today view, Week ahead → Calendar, Quick capture →
 * Analyze) or one list; for a list the classic widget comes here too. An explicit intent to our own activity: there is no
 * intent filter and no link behind it. `MainActivity` hands [destinationOf] and [checklistIdOf] to [DeskWidgetTap], which opens
 * it once the app shell is up.
 */
object DeskWidgetIntents {

    const val ACTION_OPEN = "com.antonchuraev.homesearchchecklist.widget.desk.OPEN"
    const val EXTRA_DESTINATION = "desk_widget_destination"
    const val EXTRA_CHECKLIST_ID = "desk_widget_checklist_id"
    const val EXTRA_FILL_ID = "desk_widget_fill_id"

    /**
     * `Capture*` = the Analyze screen with that source already chosen, the same door the desk's capture tile uses.
     * [MorningSummary] = the Today view, opened from the morning notification and not from a widget.
     */
    enum class Destination { Today, Calendar, CapturePhoto, CapturePdf, CaptureLink, MorningSummary, Inbox, MorningSummaryInbox }

    fun open(context: Context, destination: Destination): Intent = open(context).putExtra(EXTRA_DESTINATION, destination.name)

    /**
     * Not the reminders' ACTION_OPEN_CHECKLIST: a tap on that is reported as a tap on a notification.
     *
     * @param fillId the named fill of the list to open in its place.
     */
    fun openChecklist(context: Context, checklistId: Long, fillId: Long? = null): Intent =
        open(context).putExtra(EXTRA_CHECKLIST_ID, checklistId).apply { if (fillId != null) putExtra(EXTRA_FILL_ID, fillId) }

    private fun open(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun destinationOf(intent: Intent?): Destination? {
        if (intent?.action != ACTION_OPEN) return null
        val name = intent.getStringExtra(EXTRA_DESTINATION) ?: return null
        return Destination.entries.firstOrNull { it.name == name }
    }

    fun checklistIdOf(intent: Intent?): Long? {
        if (intent?.action != ACTION_OPEN || !intent.hasExtra(EXTRA_CHECKLIST_ID)) return null
        return intent.getLongExtra(EXTRA_CHECKLIST_ID, 0L)
    }

    fun fillIdOf(intent: Intent?): Long? {
        if (intent?.action != ACTION_OPEN || !intent.hasExtra(EXTRA_FILL_ID)) return null
        return intent.getLongExtra(EXTRA_FILL_ID, 0L)
    }
}
