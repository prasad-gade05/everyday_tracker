package com.everydaytracker.app.sleep

import com.everydaytracker.app.data.SleepEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sqrt

fun stopLocalDate(sleep: SleepEntity): LocalDate =
    Instant.ofEpochMilli(sleep.stopMs).atZone(ZoneId.systemDefault()).toLocalDate()

fun msToLocalDateTime(ms: Long): LocalDateTime =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

/** Plees formatDuration: H:MM compact, H:MM:SS otherwise. */
fun formatDuration(ms: Long, compact: Boolean = true): String {
    val totalSec = (ms.coerceAtLeast(0) / 1000)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (compact) "%d:%02d".format(h, m) else "%d:%02d:%02d".format(h, m, s)
}

/** Plees formatTimestamp: yyyy-MM-dd HH:mm (compact) or with seconds+offset. */
fun formatTimestamp(ms: Long, compact: Boolean = true): String {
    val pattern = if (compact) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd HH:mm:ss XXX"
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(pattern, Locale.US))
}

fun formatTimeOfDay(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

fun median(values: List<Double>): Double {
    if (values.isEmpty()) return 0.0
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
}

data class SleepDashboard(
    val count: Int,
    val averageSleepMs: Long?, // mean of individual durations
    val dailyAverageMs: Long?, // mean/median of per-day sums
    val filtered: List<SleepEntity>
)

/**
 * Plees dashboard stats. [afterMs] filter applies to stop_date (dashboard duration).
 * Daily stat groups sums by stop date; empty days optionally ignored.
 */
fun sleepDashboard(
    all: List<SleepEntity>,
    afterMs: Long,
    useMedian: Boolean,
    ignoreEmptyDays: Boolean,
    periodDays: Int
): SleepDashboard {
    val filtered = all.filter { it.stopMs > afterMs }
    val count = filtered.size
    val avgSleep = if (count == 0) null else filtered.sumOf { it.lengthMs } / count
    val perDay = filtered.groupBy { stopLocalDate(it) }.mapValues { (_, v) -> v.sumOf { it.lengthMs } }
    val daily: Long? = when {
        perDay.isEmpty() -> null
        ignoreEmptyDays -> {
            val vals = perDay.values.map { it.toDouble() }
            (if (useMedian) median(vals) else vals.average()).toLong()
        }
        else -> {
            // Denominator =explicit period days, or span from first to last day (all-time).
            val denom = if (periodDays > 0) periodDays else {
                val dates = perDay.keys
                val span = (dates.max().toEpochDay() - dates.min().toEpochDay() + 1).toInt()
                span.coerceAtLeast(1)
            }
            (perDay.values.sum().toDouble() / denom).toLong()
        }
    }
    return SleepDashboard(count, avgSleep, daily, filtered)
}

/** Fixed windows for the Statistics screen: 7/14/30/365/all days. */
fun sleepDashboardForWindow(all: List<SleepEntity>, windowDays: Int, useMedian: Boolean, ignoreEmptyDays: Boolean): SleepDashboard {
    val after = if (windowDays == 0) 0L else System.currentTimeMillis() - windowDays * 24L * 3600_000L
    return sleepDashboard(all, after, useMedian, ignoreEmptyDays, windowDays)
}

fun cumulativeAverage(values: List<Double>): List<Double> {
    val out = mutableListOf<Double>()
    var sum = 0.0
    values.forEachIndexed { i, v ->
        sum += v
        out += sum / (i + 1)
    }
    return out
}

fun cumulativeSum(values: List<Double>): List<Double> {
    val out = mutableListOf<Double>()
    var sum = 0.0
    values.forEach { sum += it; out += sum }
    return out
}

/** Population variance of the values seen up to each index. */
fun cumulativeVariance(values: List<Double>): List<Double> {
    val out = mutableListOf<Double>()
    val seen = mutableListOf<Double>()
    for (v in values) {
        seen += v
        val mean = seen.average()
        out += seen.sumOf { (it - mean) * (it - mean) } / seen.size
    }
    return out
}

data class SleepDaySeries(
    val dates: List<LocalDate>,
    val lengthHours: List<Double>,
    val cumulativeAvgLength: List<Double>,
    val deficit: List<Double>,       // length - ideal, per day
    val cumulativeDeficit: List<Double>,
    val startOffsetHours: List<Double>, // earliest start time-of-day, hours
    val stopOffsetHours: List<Double>,  // latest stop time-of-day, hours
    val rating: List<Double>,           // per-day average rating (unrated=0)
    val variance: List<Double>,
    val stdDev: List<Double>
)

/** Day series over distinct stop dates (Plees GraphsActivity conventions). */
fun sleepDaySeries(sleeps: List<SleepEntity>, idealHours: Double): SleepDaySeries {
    val byDay = sleeps.groupBy { stopLocalDate(it) }.toSortedMap()
    val dates = byDay.keys.toList()
    val lengths = dates.map { d -> byDay.getValue(d).sumOf { it.lengthMs } / 3600_000.0 }
    val deficit = lengths.map { it - idealHours }
    val startOffsets = dates.map { d ->
        val t = byDay.getValue(d).minOf { it.startMs }
        val ldt = msToLocalDateTime(t)
        ldt.hour + ldt.minute / 60.0 + ldt.second / 3600.0
    }
    val stopOffsets = dates.map { d ->
        val t = byDay.getValue(d).maxOf { it.stopMs }
        val ldt = msToLocalDateTime(t)
        ldt.hour + ldt.minute / 60.0 + ldt.second / 3600.0
    }
    val ratings = dates.map { d -> byDay.getValue(d).map { it.rating.toDouble() }.average() }
    val variance = cumulativeVariance(lengths)
    return SleepDaySeries(
        dates = dates,
        lengthHours = lengths,
        cumulativeAvgLength = cumulativeAverage(lengths),
        deficit = deficit,
        cumulativeDeficit = cumulativeSum(deficit),
        startOffsetHours = startOffsets,
        stopOffsetHours = stopOffsets,
        rating = ratings,
        variance = variance,
        stdDev = variance.map { sqrt(it) }
    )
}

enum class SleepGraphType(val label: String) {
    DEFICIT("Deficit / surplus"), LENGTH("Length"), START("Start time"),
    STOP("Stop time"), RATING("Rating"), VARIANCE("Variance")
}
