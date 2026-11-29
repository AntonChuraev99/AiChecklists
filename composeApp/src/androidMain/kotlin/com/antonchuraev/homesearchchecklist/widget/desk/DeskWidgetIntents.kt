package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.content.Intent
import com.antonchuraev.homesearchchecklist.MainActivity

/**
 * Taps on a desk launcher widget that open a SCREEN rather than one list (Today → the Today view,
 * Week ahead → Calendar, DESIGN_SPEC §3.1 / §3.5). `MainActivity` reads [destinationOf] on cold start
 * (after navigation is ready) and in `onNewIntent`.
 */
object DeskWidgetIntents {

    const val ACTION_OPEN = "com.antonchuraev.homesearchchecklist.widget.desk.OPEN"
    const val EXTRA_DESTINATION = "desk_widget_destination"

    enum class Destination { Today, Calendar }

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
