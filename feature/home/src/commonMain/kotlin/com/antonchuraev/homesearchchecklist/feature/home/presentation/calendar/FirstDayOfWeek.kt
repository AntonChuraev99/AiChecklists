package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import kotlinx.datetime.DayOfWeek

/** The day a week starts on in the user's region: Monday in Europe, Sunday in the US and India. */
internal expect fun localeFirstDayOfWeek(): DayOfWeek
