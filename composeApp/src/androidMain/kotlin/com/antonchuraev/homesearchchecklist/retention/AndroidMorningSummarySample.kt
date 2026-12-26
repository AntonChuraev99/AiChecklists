package com.antonchuraev.homesearchchecklist.retention

import android.content.Context
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryMessage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummarySample
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.widget.inLanguage
import kotlinx.coroutines.flow.first

/** [morningSummaryText] for a day of one task. */
internal class AndroidMorningSummarySample(
    private val context: Context,
    private val languages: LanguageRepository,
) : MorningSummarySample {

    override suspend fun of(task: String, dueAtMillis: Long?): MorningSummaryMessage {
        val timed = dueAtMillis?.let {
            TodayReminderInfo.ItemLevel(
                checklistId = 0L,
                checklistName = "",
                fillId = 0L,
                itemId = "",
                itemText = task,
                reminderAt = it,
                isRecurring = false,
            )
        }
        val text = morningSummaryText(
            context = context.inLanguage(languages.language.first()),
            ahead = listOfNotNull(timed),
            stayed = 0,
            untimed = if (timed == null) listOf(task) else emptyList(),
        )
        return checkNotNull(text) { "a day with one task has a summary" }.let { MorningSummaryMessage(it.title, it.body) }
    }
}
