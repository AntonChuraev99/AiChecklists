package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.time.Instant

// The sky over the Today tile, as pure functions of the time: which step of the day it is, what waits in the
// coming day, how much of the moon is lit. The tile and the launcher widget both ask here.

/** The three steps of the Today field: they follow the person's day, not the astronomical one. */
enum class DeskSky { Day, Evening, Night }

/** Day 07-18, evening 18-22, night 22-07, by the local [hour] (0..23). */
fun deskSkyStep(hour: Int): DeskSky = when (hour) {
    in 7..17 -> DeskSky.Day
    in 18..21 -> DeskSky.Evening
    else -> DeskSky.Night
}

/** [deskSkyStep] for a tile that shows [heroDay]: once it shows tomorrow, today is over and it is night. */
fun deskSkyStep(hour: Int, heroDay: DeskHeroDay): DeskSky =
    if (heroDay == DeskHeroDay.Tomorrow) DeskSky.Night else deskSkyStep(hour)

/** The Today field at this step. */
val DeskSky.colors: AppTileColors
    get() = when (this) {
        DeskSky.Day -> AppTilePalette.Blue
        DeskSky.Evening -> AppTilePalette.BlueEvening
        DeskSky.Night -> AppTilePalette.BlueNight
    }

/** The sun at this step; at night there is none. */
val DeskSky.sun: Color get() = if (this == DeskSky.Evening) AppTilePalette.SunEvening else AppTilePalette.Sun

internal fun deskHourOf(millis: Long, timeZone: TimeZone): Int = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).hour

/**
 * What the night sky shows. A thing is a ring or a star, never both.
 *
 * @property rings open things due before the morning (and overdue ones): they stand on the moon's path.
 * @property stars how many open things the coming day holds after that, untimed ones included; uncapped.
 * @property fromMillis 22:00, where the moon rises; [toMillis] 07:00, where it sets.
 */
data class DeskNight(val rings: List<DeskDayMark>, val stars: Int, val fromMillis: Long, val toMillis: Long)

/**
 * The night at [nowMillis]: the one that begins tonight, or after midnight the one that is ending. The coming day is
 * tomorrow before midnight and today after it.
 *
 * @param dayMarks the hero day's marks (`DeskTodaySummary.dayMarks`).
 * @param tomorrowMarks tomorrow's open ones (`DeskTodaySummary.tomorrowMarks`).
 */
fun deskNight(heroDay: DeskHeroDay, dayMarks: List<DeskDayMark>, tomorrowMarks: List<DeskDayMark>, nowMillis: Long, timeZone: TimeZone): DeskNight {
    val now = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(timeZone)
    val ending = heroDay == DeskHeroDay.Today && now.hour < 12
    val evening = if (ending) now.date.plus(-1, DateTimeUnit.DAY) else now.date
    fun at(date: LocalDate, hour: Int) = LocalDateTime(date, LocalTime(hour, 0)).toInstant(timeZone).toEpochMilliseconds()
    val to = at(evening.plus(1, DateTimeUnit.DAY), 7)
    val coming = when {
        ending -> dayMarks
        heroDay == DeskHeroDay.Tomorrow -> tomorrowMarks.ifEmpty { dayMarks }
        else -> tomorrowMarks
    }
    val today = if (ending || heroDay == DeskHeroDay.Tomorrow) emptyList() else dayMarks
    fun DeskDayMark.beforeMorning() = atMillis != null && atMillis < to
    return DeskNight(
        rings = (today + coming).filter { it.state != DeskMarkState.Done && it.beforeMorning() },
        stars = coming.count { it.state == DeskMarkState.Open && !it.beforeMorning() },
        fromMillis = at(evening, 22),
        toMillis = to,
    )
}

// ─── The moon ───────────────────────────────────────────────────────────────

/** Days between two new moons, on average; the true moon strays from it by half a day or so. */
private const val SynodicMonth = 29.53059

/** The new moon of 6 January 2000, 18:14 UTC, as an epoch day. */
private const val KnownNewMoon = 10_962.76

/** How far the moon is through its month on [date]: 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
fun deskMoonPhase(date: LocalDate): Float {
    val months = (date.toEpochDays() + 0.5 - KnownNewMoon) / SynodicMonth
    return (months - kotlin.math.floor(months)).toFloat()
}

/**
 * The lit part of the moon's disc at its equator, from left to right, in radii (-1..1). The light comes from the
 * right while the moon grows, from the left when it is seen from the [southern] hemisphere.
 */
internal fun deskMoonLit(phase: Float, southern: Boolean): ClosedFloatingPointRange<Float> {
    val terminator = cos(2f * PI.toFloat() * phase)
    val lit = if (phase < 0.5f) terminator..1f else -1f..-terminator
    return if (southern) -lit.endInclusive..-lit.start else lit
}

/** Whether a time zone lies south of the equator, by its name: the phone's place is not asked for. */
fun deskIsSouthern(timeZone: TimeZone): Boolean =
    timeZone.id in SouthernZones || SouthernRegions.any { timeZone.id.startsWith(it) }

private val SouthernRegions = listOf("Australia/", "Antarctica/", "America/Argentina/", "Brazil/", "Chile/")

private val SouthernZones: Set<String> =
    (
        "America/Araguaina America/Asuncion America/Bahia America/Belem America/Buenos_Aires America/Campo_Grande America/Catamarca America/Cordoba " +
            "America/Coyhaique America/Cuiaba America/Eirunepe America/Fortaleza America/Guayaquil America/Jujuy America/La_Paz America/Lima " +
            "America/Maceio America/Manaus America/Mendoza America/Montevideo America/Noronha America/Porto_Acre America/Porto_Velho America/Punta_Arenas " +
            "America/Recife America/Rio_Branco America/Rosario America/Santarem America/Santiago America/Sao_Paulo Africa/Blantyre " +
            "Africa/Brazzaville Africa/Bujumbura Africa/Dar_es_Salaam Africa/Gaborone Africa/Harare Africa/Johannesburg Africa/Kigali " +
            "Africa/Kinshasa Africa/Luanda Africa/Lubumbashi Africa/Lusaka Africa/Maputo Africa/Maseru Africa/Mbabane Africa/Nairobi Africa/Windhoek " +
            "Asia/Dili Asia/Jakarta Asia/Jayapura Asia/Makassar Asia/Ujung_Pandang Atlantic/South_Georgia Atlantic/St_Helena Atlantic/Stanley " +
            "Indian/Antananarivo Indian/Chagos Indian/Christmas Indian/Cocos Indian/Comoro Indian/Kerguelen Indian/Mahe Indian/Mauritius Indian/Mayotte " +
            "Indian/Reunion NZ NZ-CHAT Pacific/Apia Pacific/Auckland Pacific/Bougainville Pacific/Chatham Pacific/Easter Pacific/Efate " +
            "Pacific/Fakaofo Pacific/Fiji Pacific/Funafuti Pacific/Galapagos Pacific/Gambier Pacific/Guadalcanal Pacific/Marquesas Pacific/Nauru Pacific/Niue " +
            "Pacific/Norfolk Pacific/Noumea Pacific/Pago_Pago Pacific/Pitcairn Pacific/Port_Moresby Pacific/Rarotonga Pacific/Samoa Pacific/Tahiti " +
            "Pacific/Tongatapu Pacific/Wallis"
    ).split(' ').toSet()

// ─── The stars ──────────────────────────────────────────────────────────────

/** The most stars a sky holds, and what is left of it in an arc as narrow as a tile's corner. */
private const val StarsMax = 7
private const val StarsMaxNarrow = 4
private const val NarrowArc = 80f

/** Where a star may stand, as shares of the width and of the height above the horizon, in the order they light up. */
private val StarSlots = listOf(
    .09f to .30f, .91f to .24f, .40f to .70f, .70f to .66f, .27f to .12f, .55f to .55f,
    .78f to .08f, .16f to .55f, .84f to .52f, .52f to .84f, .60f to .05f,
)

/** Something on the night path a star keeps clear of. */
internal class DeskSkyDisc(val at: Offset, val radius: Float)

/**
 * The places of up to [count] stars in a sky [width] x [base], all in dp: the slots that touch neither the [moon], a
 * ring nor the [path]. The first one is the brightest ([starRadius] of 0).
 */
internal fun deskStarSpots(count: Int, width: Float, base: Float, moon: DeskSkyDisc, rings: List<DeskSkyDisc>, path: List<Offset>, starRadius: (Int) -> Float): List<Offset> {
    val spots = mutableListOf<Offset>()
    val most = minOf(count, if (width < NarrowArc) StarsMaxNarrow else StarsMax)
    for ((x, y) in StarSlots) {
        if (spots.size >= most) break
        val r = starRadius(spots.size)
        val at = Offset((width * x).coerceIn(r, width - r), (base * y).coerceAtLeast(r + 0.5f))
        val clear = at.awayFrom(moon.at) >= moon.radius + 6f &&
            rings.all { at.awayFrom(it.at) >= maxOf(7f, it.radius + r + 1f) } &&
            path.zipWithNext().all { (a, b) -> at.awayFrom(a, b) >= maxOf(4f, r + 1.5f) }
        if (clear) spots += at
    }
    return spots
}

private fun Offset.awayFrom(other: Offset): Float = hypot(x - other.x, y - other.y)

/** Distance to the segment [a]-[b]. */
private fun Offset.awayFrom(a: Offset, b: Offset): Float {
    val d = b - a
    val along = (((x - a.x) * d.x + (y - a.y) * d.y) / (d.x * d.x + d.y * d.y).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
    return awayFrom(a + d * along)
}
