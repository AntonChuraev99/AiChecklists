package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import kotlinx.datetime.DayOfWeek
import platform.Foundation.NSCalendar

internal actual fun localeFirstDayOfWeek(): DayOfWeek =
    dayOfWeekFromSundayBased(NSCalendar.currentCalendar.firstWeekday.toInt())
