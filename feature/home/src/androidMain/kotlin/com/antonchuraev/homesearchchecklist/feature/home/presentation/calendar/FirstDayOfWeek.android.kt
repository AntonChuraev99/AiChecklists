package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import java.util.Calendar
import kotlinx.datetime.DayOfWeek

internal actual fun localeFirstDayOfWeek(): DayOfWeek = dayOfWeekFromSundayBased(Calendar.getInstance().firstDayOfWeek)
