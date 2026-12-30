package com.everydaytracker.app.habits

import com.everydaytracker.app.data.CompletionEntity
import com.everydaytracker.app.data.GoalEntity
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.data.csvToList
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** All dates are local "YYYY-MM-DD" strings, mirroring the web app's dateUtils. */

fun todayLocal(): LocalDate = LocalDate.now()

fun LocalDate.toDateStr(): String = toString() // ISO_LOCAL_DATE

fun parseLocalDateOrNull(value: String?): LocalDate? {
    if (value.isNullOrBlank()) return null
    return try {
        // Strict: must be a real calendar date in YYYY-MM-DD form.
        if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(value.trim())) return null
        LocalDate.parse(value.trim())
    } catch (e: Exception) {
        null
    }
}

fun isValidLocalDateStr(value: String?): Boolean = parseLocalDateOrNull(value) != null

fun diffDays(end: LocalDate, start: LocalDate): Int = (end.toEpochDay() - start.toEpochDay()).toInt()

/** 0=Sunday .. 6=Saturday (JS Date.getDay() convention). */
fun LocalDate.sun0Weekday(): Int = dayOfWeek.value % 7

fun fmtLocal(date: LocalDate, pattern: String): String =
    date.format(DateTimeFormatter.ofPattern(pattern, Locale.US))

fun fmtStrDate(dateStr: String, pattern: String): String =
    parseLocalDateOrNull(dateStr)?.let { fmtLocal(it, pattern) } ?: dateStr

val WEEKDAY_LABELS_SUN = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
val WEEKDAY_SHORT_SUN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
/** Monday-first order used by the web UI. */
val WEEKDAY_ORDER_MON = listOf(1, 2, 3, 4, 5, 6, 0)

fun HabitEntity.createdLocalDate(): LocalDate =
    Instant.ofEpochMilli(createdAtMs).atZone(ZoneId.systemDefault()).toLocalDate()

fun HabitEntity.daysList(): List<Int> = daysOfWeek.csvToList().mapNotNull { it.toIntOrNull() }

fun isPausedOn(habit: HabitEntity, date: LocalDate): Boolean {
    if (!habit.isPaused) return false
    val until = parseLocalDateOrNull(habit.pausedUntil) ?: return true
    return !date.isAfter(until)
}

fun isExpiredOn(habit: HabitEntity, date: LocalDate): Boolean {
    if (!habit.isTemporary || habit.endDate.isNullOrBlank()) return false
    val end = parseLocalDateOrNull(habit.endDate) ?: return false
    return date.isAfter(end)
}

/** Port of isHabitActiveOnDateString: current flags apply to every date (web quirk kept). */
fun isActiveOn(habit: HabitEntity, date: LocalDate): Boolean {
    if (habit.isDeleted) return false
    if (date.isBefore(habit.createdLocalDate())) return false
    if (isPausedOn(habit, date)) return false
    if (isExpiredOn(habit, date)) return false
    val days = habit.daysList()
    if (days.isEmpty()) return true
    return days.contains(date.sun0Weekday())
}

fun scheduleText(habit: HabitEntity): String {
    val days = habit.daysList()
    if (days.isEmpty()) return "Every day"
    val sorted = days.sortedWith(compareBy { WEEKDAY_ORDER_MON.indexOf(it) })
    return sorted.joinToString(", ") { WEEKDAY_SHORT_SUN[it] }
}

fun completedKeys(completions: List<CompletionEntity>): Set<String> =
    completions.map { "${it.habitId}|${it.date}" }.toSet()

fun isCompletedOn(completed: Set<String>, habitId: String, date: LocalDate): Boolean =
    completed.contains("$habitId|${date.toDateStr()}")

/** Exact port of calculateHabitStreak (365 iterations, first-day grace). */
fun currentStreak(
    habit: HabitEntity,
    completions: List<CompletionEntity>,
    reference: LocalDate = todayLocal()
): Int {
    if (habit.isDeleted) return 0
    if (isPausedOn(habit, reference)) return 0
    if (isExpiredOn(habit, reference)) return 0
    val done = completions.filter { it.habitId == habit.id }.map { it.date }.toSet()
    val created = habit.createdLocalDate()
    var cursor = reference
    var streak = 0
    var firstDay = true
    repeat(365) {
        if (cursor.isBefore(created)) return streak
        if (isActiveOn(habit, cursor)) {
            if (done.contains(cursor.toDateStr())) streak++
            else if (!firstDay) return streak
        }
        firstDay = false
        cursor = cursor.minusDays(1)
    }
    return streak
}

/** Exact port of calculateBestHabitStreak. */
fun bestStreak(
    habit: HabitEntity,
    completions: List<CompletionEntity>,
    currentDate: LocalDate = todayLocal()
): Int {
    if (habit.isDeleted) return 0
    val done = completions.filter { it.habitId == habit.id }.map { it.date }.toSet()
    if (done.isEmpty()) return 0
    val created = habit.createdLocalDate()
    val earliestCompletion = done.min()
    val earliest = if (created.toDateStr() < earliestCompletion) created else parseLocalDateOrNull(earliestCompletion) ?: created
    val lookbackLimit = currentDate.minusDays(1825)
    val startDate = if (earliest.isBefore(lookbackLimit)) lookbackLimit else earliest
    val totalDays = diffDays(currentDate, startDate)
    if (totalDays < 0) return 0
    var best = 0
    var current = 0
    for (offset in 0..totalDays) {
        val date = startDate.plusDays(offset.toLong())
        if (!isActiveOn(habit, date)) continue
        if (done.contains(date.toDateStr())) {
            current++
            best = max(best, current)
        } else current = 0
    }
    return best
}

/** Port of getPerfectDaysCount: distinct completion dates ∪ {today}, ≥1 active & all done. */
fun perfectDaysCount(
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    today: LocalDate = todayLocal()
): Int {
    val keys = completedKeys(completions)
    val dates = completions.map { it.date }.toSet() + today.toDateStr()
    var count = 0
    for (d in dates) {
        val date = parseLocalDateOrNull(d) ?: continue
        val active = habits.filter { isActiveOn(it, date) }
        if (active.isEmpty()) continue
        if (active.all { isCompletedOn(keys, it.id, date) }) count++
    }
    return count
}

fun completionRatePercent(
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    date: LocalDate = todayLocal()
): Int {
    val active = habits.filter { isActiveOn(it, date) }
    if (active.isEmpty()) return 0
    val keys = completedKeys(completions)
    val done = active.count { isCompletedOn(keys, it.id, date) }
    return (done * 100f / active.size).roundToInt()
}

// ---------------------------------------------------------------- goals

enum class GoalStatus { UPCOMING, ACTIVE, COMPLETED }

fun goalStatus(goal: GoalEntity, today: LocalDate = todayLocal()): GoalStatus {
    val start = parseLocalDateOrNull(goal.startDate) ?: today
    val end = parseLocalDateOrNull(goal.endDate) ?: today
    return when {
        today.isBefore(start) -> GoalStatus.UPCOMING
        today.isAfter(end) -> GoalStatus.COMPLETED
        else -> GoalStatus.ACTIVE
    }
}

fun goalTotalDays(goal: GoalEntity): Int {
    val s = parseLocalDateOrNull(goal.startDate) ?: return 0
    val e = parseLocalDateOrNull(goal.endDate) ?: return 0
    return diffDays(e, s) + 1
}

data class GoalDayCell(val date: LocalDate, val completed: Int, val target: Int, val percent: Int, val isToday: Boolean, val isFuture: Boolean)

data class GoalMetrics(
    val totalDays: Int,
    val status: GoalStatus,
    val daysElapsed: Int,
    val daysRemaining: Int,
    val daysUntilStart: Int,
    val linkedHabits: List<HabitEntity>,
    val pausedHabits: List<HabitEntity>,
    val dailyTarget: Int,
    val dailyCompleted: Int,
    val dailyPercent: Int,
    val completedActions: Int,
    val totalTargetActions: Int,
    val overallPercent: Int,
    val pacePercent: Int,
    val dayCells: List<GoalDayCell>
)

/** Exact port of getGoalMetrics, including its spec denominator (totalDays × activeLinked). */
fun goalMetrics(
    goal: GoalEntity,
    linkedHabitIds: List<String>,
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    today: LocalDate = todayLocal()
): GoalMetrics {
    val totalDays = goalTotalDays(goal)
    val status = goalStatus(goal, today)
    val start = parseLocalDateOrNull(goal.startDate) ?: today
    val end = parseLocalDateOrNull(goal.endDate) ?: today
    val idSet = linkedHabitIds.toSet()
    val linked = habits.filter { !it.isDeleted && idSet.contains(it.id) }
    val paused = linked.filter { isPausedOn(it, today) }
    val activeLinked = linked.filter { !isPausedOn(it, today) }

    val daysElapsed = when (status) {
        GoalStatus.UPCOMING -> 0
        GoalStatus.COMPLETED -> totalDays
        GoalStatus.ACTIVE -> diffDays(today, start) + 1
    }
    val daysRemaining = when (status) {
        GoalStatus.UPCOMING -> totalDays
        GoalStatus.COMPLETED -> 0
        GoalStatus.ACTIVE -> diffDays(end, today) + 1
    }
    val daysUntilStart = if (status == GoalStatus.UPCOMING) diffDays(start, today) else 0

    val keys = completedKeys(completions)
    val referenceDate = when (status) {
        GoalStatus.COMPLETED -> end
        GoalStatus.UPCOMING -> start
        GoalStatus.ACTIVE -> today
    }
    val dailyHabits = activeLinked.filter { isActiveOn(it, referenceDate) }
    val dailyTarget = dailyHabits.size
    val dailyCompleted = dailyHabits.count { isCompletedOn(keys, it.id, referenceDate) }
    val dailyPercent = if (dailyTarget > 0) (dailyCompleted * 100f / dailyTarget).roundToInt() else 0

    val lastCountedDate: LocalDate? = if (status == GoalStatus.UPCOMING) null else if (today.isBefore(end)) today else end

    var completedActions = 0
    val cells = mutableListOf<GoalDayCell>()
    for (offset in 0 until totalDays) {
        val date = start.plusDays(offset.toLong())
        val due = activeLinked.filter { isActiveOn(it, date) }
        val doneForDay = due.count { isCompletedOn(keys, it.id, date) }
        if (lastCountedDate != null && !date.isAfter(lastCountedDate)) completedActions += doneForDay
        cells += GoalDayCell(
            date = date,
            completed = doneForDay,
            target = due.size,
            percent = if (due.isNotEmpty()) (doneForDay * 100f / due.size).roundToInt() else 0,
            isToday = date == today,
            isFuture = date.isAfter(today)
        )
    }
    val totalTargetActions = totalDays * activeLinked.size
    val overallPercent = if (totalTargetActions > 0) (completedActions * 100f / totalTargetActions).roundToInt() else 0
    val expected = daysElapsed * activeLinked.size
    val pacePercent = if (expected > 0) (completedActions * 100f / expected).roundToInt() else 0

    return GoalMetrics(totalDays, status, daysElapsed, daysRemaining, daysUntilStart, linked, paused, dailyTarget, dailyCompleted, dailyPercent, completedActions, totalTargetActions, overallPercent, pacePercent, cells)
}

fun goalTimeLabel(m: GoalMetrics): String = when (m.status) {
    GoalStatus.UPCOMING -> "Starts in ${m.daysUntilStart}d • ${m.totalDays} days total"
    GoalStatus.COMPLETED -> "Completed • 0 days remaining"
    GoalStatus.ACTIVE -> "Day ${m.daysElapsed} of ${m.totalDays} • ${if (m.daysRemaining == 1) "Last day!" else "${m.daysRemaining} days remaining"}"
}

fun goalDailyLabel(goal: GoalEntity, m: GoalMetrics): String = when (m.status) {
    GoalStatus.UPCOMING -> {
        val start = m.dayCells.firstOrNull()?.date ?: todayLocal()
        if (m.dailyTarget > 0) "Starts ${fmtLocal(start, "MMM d")} • ${m.dailyTarget} due" else "Starts ${fmtLocal(start, "MMM d")}"
    }
    GoalStatus.COMPLETED ->
        if (m.dailyTarget > 0) "${m.dailyCompleted} / ${m.dailyTarget} on final day" else "No habits due on final day"
    GoalStatus.ACTIVE ->
        if (m.dailyTarget == 0) "No habits due today" else "${m.dailyCompleted} / ${m.dailyTarget} due today"
}

fun goalDateSpan(goal: GoalEntity): String {
    val start = parseLocalDateOrNull(goal.startDate) ?: return ""
    val end = parseLocalDateOrNull(goal.endDate) ?: return ""
    val endPattern = if (goal.startDate.take(4) == goal.endDate.take(4)) "MMM d" else "MMM d, yyyy"
    return "${fmtLocal(start, "MMM d")} – ${fmtLocal(end, endPattern)} • ${goalTotalDays(goal)} days"
}

// ---------------------------------------------------------------- analytics

data class DayStats(val date: LocalDate, val active: Int, val completed: Int, val percent: Int, val hasData: Boolean)

data class RangeSummary(val days: List<DayStats>, val activeDays: Int, val totalCompleted: Int, val averagePercent: Int, val bestDay: DayStats?)

fun dayStats(habits: List<HabitEntity>, completions: List<CompletionEntity>, date: LocalDate, habitId: String? = null): DayStats {
    val active = habits.filter { !it.isDeleted && (habitId == null || it.id == habitId) && isActiveOn(it, date) }
    if (active.isEmpty()) return DayStats(date, 0, 0, 0, false)
    val keys = completedKeys(completions)
    val done = active.count { isCompletedOn(keys, it.id, date) }
    return DayStats(date, active.size, done, (done * 100f / active.size).roundToInt(), true)
}

fun dailyStats(habits: List<HabitEntity>, completions: List<CompletionEntity>, start: LocalDate, end: LocalDate, habitId: String? = null): List<DayStats> {
    val total = diffDays(end, start)
    if (total < 0) return emptyList()
    return (0..total).map { dayStats(habits, completions, start.plusDays(it.toLong()), habitId) }
}

fun summarize(days: List<DayStats>): RangeSummary {
    val tracked = days.filter { it.hasData }
    val avg = if (tracked.isNotEmpty()) (tracked.sumOf { it.percent } / tracked.size.toFloat()).roundToInt() else 0
    var best: DayStats? = null
    for (d in tracked) if (best == null || d.percent > best.percent) best = d
    return RangeSummary(days, tracked.size, tracked.sumOf { it.completed }, avg, best)
}

data class RhythmDay(val day: Int, val label: String, val shortLabel: String, val percent: Int, val trackedDays: Int, val hasData: Boolean)

data class WeeklyRhythm(val days: List<RhythmDay>, val bestDay: RhythmDay?, val quietestDay: RhythmDay?, val weekendAverage: Int?, val weekdayAverage: Int?, val trackedDays: Int)

fun weeklyRhythm(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 30, today: LocalDate = todayLocal()): WeeklyRhythm {
    val stats = dailyStats(habits, completions, today.minusDays((days - 1).toLong()), today)
    val buckets = mutableMapOf<Int, Pair<Int, Int>>()
    for (d in stats) {
        if (!d.hasData) continue
        val dow = d.date.sun0Weekday()
        val (tot, cnt) = buckets[dow] ?: (0 to 0)
        buckets[dow] = (tot + d.percent) to (cnt + 1)
    }
    val rhythm = WEEKDAY_ORDER_MON.map { day ->
        val (tot, cnt) = buckets[day] ?: (0 to 0)
        RhythmDay(day, WEEKDAY_LABELS_SUN[day], WEEKDAY_SHORT_SUN[day], if (cnt > 0) (tot / cnt.toFloat()).roundToInt() else 0, cnt, cnt > 0)
    }
    val withData = rhythm.filter { it.hasData }
    var best: RhythmDay? = null
    var quiet: RhythmDay? = null
    for (r in withData) {
        if (best == null || r.percent > best.percent) best = r
        if (quiet == null || r.percent < quiet.percent) quiet = r
    }
    fun avg(list: List<RhythmDay>): Int? {
        val p = list.filter { it.hasData }
        return if (p.isEmpty()) null else (p.sumOf { it.percent } / p.size.toFloat()).roundToInt()
    }
    return WeeklyRhythm(rhythm, best, quiet, avg(rhythm.filter { it.day == 0 || it.day == 6 }), avg(rhythm.filter { it.day in 1..5 }), withData.size)
}

data class HabitDot(val date: LocalDate, val scheduled: Boolean, val completed: Boolean)

fun habitDots(habit: HabitEntity, completions: List<CompletionEntity>, days: Int = 30, today: LocalDate = todayLocal()): List<HabitDot> {
    val done = completions.filter { it.habitId == habit.id }.map { it.date }.toSet()
    val start = today.minusDays((days - 1).toLong())
    return (0 until days).map { i ->
        val date = start.plusDays(i.toLong())
        val scheduled = isActiveOn(habit, date)
        HabitDot(date, scheduled, scheduled && done.contains(date.toDateStr()))
    }
}

data class HabitPairing(val habitA: HabitEntity, val habitB: HabitEntity, val sharedDays: Int, val togetherDays: Int, val rate: Int)

fun habitPairings(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 60, today: LocalDate = todayLocal(), limit: Int = 3): List<HabitPairing> {
    val active = habits.filter { !it.isDeleted }
    if (active.size < 2) return emptyList()
    val start = today.minusDays((days - 1).toLong())
    val dates = (0 until days).map { start.plusDays(it.toLong()) }
    val keys = completedKeys(completions)
    val out = mutableListOf<HabitPairing>()
    for (i in active.indices) for (j in i + 1 until active.size) {
        val a = active[i]; val b = active[j]
        var shared = 0; var together = 0
        for (date in dates) {
            if (!isActiveOn(a, date) || !isActiveOn(b, date)) continue
            shared++
            if (isCompletedOn(keys, a.id, date) && isCompletedOn(keys, b.id, date)) together++
        }
        if (shared < 7 || together == 0) continue
        out += HabitPairing(a, b, shared, together, (together * 100f / shared).roundToInt())
    }
    return out.sortedWith(compareByDescending<HabitPairing> { it.rate }.thenByDescending { it.togetherDays }).take(limit)
}

fun pairingLabel(rate: Int): String = when {
    rate >= 70 -> "Often together"
    rate >= 40 -> "Sometimes together"
    else -> "Rarely together"
}

// ---------------------------------------------------------------- Pearson (revived dead-code analytics)

/** Exact port of calculateCorrelation. */
fun pearson(a: List<Double>, b: List<Double>): Double {
    val n = a.size
    if (b.size != n || n == 0) return 0.0
    val sum1 = a.sum(); val sum2 = b.sum()
    val sum1Sq = a.sumOf { it * it }; val sum2Sq = b.sumOf { it * it }
    val sumProd = a.indices.sumOf { a[it] * b[it] }.toDouble()
    val numerator = sumProd - (sum1 * sum2) / n
    val denominator = sqrt((sum1Sq - sum1 * sum1 / n) * (sum2Sq - sum2 * sum2 / n))
    if (denominator == 0.0) return 0.0
    return (numerator / denominator).coerceIn(-1.0, 1.0)
}

/** Binary series per habit over [days] ending today: 1 if scheduled & completed else 0; null if never scheduled. */
fun habitSeries(habit: HabitEntity, completions: List<CompletionEntity>, days: Int, today: LocalDate = todayLocal()): List<Double>? {
    val done = completions.filter { it.habitId == habit.id }.map { it.date }.toSet()
    val start = today.minusDays((days - 1).toLong())
    var anyScheduled = false
    val series = (0 until days).map { i ->
        val date = start.plusDays(i.toLong())
        val scheduled = isActiveOn(habit, date)
        if (scheduled) anyScheduled = true
        if (scheduled && done.contains(date.toDateStr())) 1.0 else 0.0
    }
    return if (anyScheduled) series else null
}

data class CorrelationPair(val a: HabitEntity, val b: HabitEntity, val r: Double)

/** All pairs sorted by |r| desc (web dead-code behaviour: matrix + top list). */
fun habitCorrelations(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 60, today: LocalDate = todayLocal()): List<CorrelationPair> {
    val active = habits.filter { !it.isDeleted }
    val series = active.mapNotNull { h -> habitSeries(h, completions, days, today)?.let { h to it } }
    val out = mutableListOf<CorrelationPair>()
    for (i in series.indices) for (j in i + 1 until series.size) {
        out += CorrelationPair(series[i].first, series[j].first, pearson(series[i].second, series[j].second))
    }
    return out.sortedByDescending { kotlin.math.abs(it.r) }
}

val HABIT_COLORS = listOf(
    "#3B82F6" to "Blue", "#EF4444" to "Red", "#10B981" to "Green", "#F59E0B" to "Yellow",
    "#8B5CF6" to "Purple", "#EC4899" to "Pink", "#06B6D4" to "Cyan", "#84CC16" to "Lime",
    "#F97316" to "Orange", "#6366F1" to "Indigo", "#14B8A6" to "Teal", "#A855F7" to "Violet"
)
