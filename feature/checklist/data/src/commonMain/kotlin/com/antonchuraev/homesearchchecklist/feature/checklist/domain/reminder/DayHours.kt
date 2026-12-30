package com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder

/**
 * What "evening" means wherever the app offers or reads a time: the capture chips, the reminder sheet, the
 * question after a new task, the onboarding example, the words "tonight" and "вечером". "Tonight" is offered
 * until this hour and not from it on. `quickReminder` of the web app (`web/src/app/lib/dates.ts`) says the same.
 */
const val EVENING_HOUR = 19
