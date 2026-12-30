package com.everydaytracker.app.sleep

import com.everydaytracker.app.data.SleepEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sqrt

private val FMT_COMPACT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
private val FMT_FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss XXX", Locale.US)
private val FMT_TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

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
    val fmt = if (compact) FMT_COMPACT else FMT_FULL
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(fmt)
}

fun formatTimeOfDay(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(FMT_TIME)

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
    val zone = ZoneId.systemDefault()
    val filtered = if (afterMs <= 0L) all else all.filter { it.stopMs > afterMs }
    val count = filtered.size
    val avgSleep = if (count == 0) null else filtered.sumOf { it.lengthMs } / count
    val perDay = HashMap<LocalDate, Long>()
    for (sleep in filtered) {
        val d = Instant.ofEpochMilli(sleep.stopMs).atZone(zone).toLocalDate()
        perDay[d] = (perDay[d] ?: 0L) + sleep.lengthMs
    }
    val daily: Long? = when {
        perDay.isEmpty() -> null
        ignoreEmptyDays -> {
            val vals = perDay.values.map { it.toDouble() }
            (if (useMedian) median(vals) else vals.average()).toLong()
        }
        else -> {
            val denom = if (periodDays > 0) periodDays else {
                var minDay = Long.MAX_VALUE
                var maxDay = Long.MIN_VALUE
                for (d in perDay.keys) {
                    val ed = d.toEpochDay()
                    if (ed < minDay) minDay = ed
                    if (ed > maxDay) maxDay = ed
                }
                (maxDay - minDay + 1).toInt().coerceAtLeast(1)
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
    val out = ArrayList<Double>(values.size)
    var sum = 0.0
    values.forEachIndexed { i, v ->
        sum += v
        out.add(sum / (i + 1))
    }
    return out
}

fun cumulativeSum(values: List<Double>): List<Double> {
    val out = ArrayList<Double>(values.size)
    var sum = 0.0
    for (v in values) {
        sum += v
        out.add(sum)
    }
    return out
}

/** O(N) population variance of the values seen up to each index (Welford's online algorithm). */
fun cumulativeVariance(values: List<Double>): List<Double> {
    val out = ArrayList<Double>(values.size)
    var count = 0
    var mean = 0.0
    var m2 = 0.0
    for (v in values) {
        count++
        val delta = v - mean
        mean += delta / count
        val delta2 = v - mean
        m2 += delta * delta2
        out.add(m2 / count)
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
    val zone = ZoneId.systemDefault()
    val byDay = sleeps.groupBy { Instant.ofEpochMilli(it.stopMs).atZone(zone).toLocalDate() }.toSortedMap()
    val dates = byDay.keys.toList()
    val n = dates.size
    val lengths = ArrayList<Double>(n)
    val deficit = ArrayList<Double>(n)
    val startOffsets = ArrayList<Double>(n)
    val stopOffsets = ArrayList<Double>(n)
    val ratings = ArrayList<Double>(n)
    for (d in dates) {
        val list = byDay.getValue(d)
        var sumLen = 0L
        var minStart = Long.MAX_VALUE
        var maxStop = Long.MIN_VALUE
        var sumRating = 0
        for (s in list) {
            sumLen += s.lengthMs
            if (s.startMs < minStart) minStart = s.startMs
            if (s.stopMs > maxStop) maxStop = s.stopMs
            sumRating += s.rating
        }
        val lenH = sumLen / 3600_000.0
        lengths.add(lenH)
        deficit.add(lenH - idealHours)
        val startLdt = Instant.ofEpochMilli(minStart).atZone(zone).toLocalDateTime()
        startOffsets.add(startLdt.hour + startLdt.minute / 60.0 + startLdt.second / 3600.0)
        val stopLdt = Instant.ofEpochMilli(maxStop).atZone(zone).toLocalDateTime()
        stopOffsets.add(stopLdt.hour + stopLdt.minute / 60.0 + stopLdt.second / 3600.0)
        ratings.add(sumRating.toDouble() / list.size)
    }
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
