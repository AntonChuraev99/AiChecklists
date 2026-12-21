package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.content.Intent
import com.antonchuraev.homesearchchecklist.MainActivity

/**
 * Taps on a desk launcher widget that open a SCREEN rather than one list (Today → the Today view,
 * Week ahead → Calendar, Quick capture → Analyze). An explicit intent to our own activity: there is no
 * intent filter and no link behind it. `MainActivity` reads [destinationOf] on cold start
 * (after navigation is ready) and in `onNewIntent`.
 */
object DeskWidgetIntents {

    const val ACTION_OPEN = "com.antonchuraev.homesearchchecklist.widget.desk.OPEN"
    const val EXTRA_DESTINATION = "desk_widget_destination"

    /** `Capture*` = the Analyze screen with that source already chosen, the same door the desk's capture tile uses. */
    enum class Destination { Today, Calendar, CapturePhoto, CapturePdf, CaptureLink }

    fun open(context: Context, destination: Destination): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN)
            .putExtra(EXTRA_DESTINATION, destination.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun destinationOf(intent: Intent?): Destination? {
        if (intent?.action != ACTION_OPEN) return null
        val name = intent.getStringExtra(EXTRA_DESTINATION) ?: return null
        return Destination.entries.firstOrNull { it.name == name }
    }
}
