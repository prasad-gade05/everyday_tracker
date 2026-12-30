package com.everydaytracker.app.habits

import com.everydaytracker.app.data.CompletionEntity
import com.everydaytracker.app.data.GoalEntity
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.data.csvToList
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** All dates are local "YYYY-MM-DD" strings, mirroring the web app's dateUtils. */

private val formatterCache = ConcurrentHashMap<String, DateTimeFormatter>()

private fun formatterFor(pattern: String): DateTimeFormatter =
    formatterCache.getOrPut(pattern) { DateTimeFormatter.ofPattern(pattern, Locale.US) }

fun todayLocal(): LocalDate = LocalDate.now()

fun LocalDate.toDateStr(): String = toString() // ISO_LOCAL_DATE

fun parseLocalDateOrNull(value: String?): LocalDate? {
    if (value.isNullOrBlank()) return null
    val s = value.trim()
    if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
    for (i in 0 until 10) {
        if (i == 4 || i == 7) continue
        val c = s[i]
        if (c < '0' || c > '9') return null
    }
    val year = (s[0] - '0') * 1000 + (s[1] - '0') * 100 + (s[2] - '0') * 10 + (s[3] - '0')
    val month = (s[5] - '0') * 10 + (s[6] - '0')
    val day = (s[8] - '0') * 10 + (s[9] - '0')
    return try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }
}

fun isValidLocalDateStr(value: String?): Boolean = parseLocalDateOrNull(value) != null

fun diffDays(end: LocalDate, start: LocalDate): Int = (end.toEpochDay() - start.toEpochDay()).toInt()

/** 0=Sunday .. 6=Saturday (JS Date.getDay() convention). */
fun LocalDate.sun0Weekday(): Int = dayOfWeek.value % 7

fun fmtLocal(date: LocalDate, pattern: String): String = date.format(formatterFor(pattern))

fun fmtStrDate(dateStr: String, pattern: String): String =
    parseLocalDateOrNull(dateStr)?.let { fmtLocal(it, pattern) } ?: dateStr

val WEEKDAY_LABELS_SUN = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
val WEEKDAY_SHORT_SUN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
/** Monday-first order used by the web UI. */
val WEEKDAY_ORDER_MON = listOf(1, 2, 3, 4, 5, 6, 0)

fun HabitEntity.createdLocalDate(): LocalDate =
    Instant.ofEpochMilli(createdAtMs).atZone(ZoneId.systemDefault()).toLocalDate()

fun HabitEntity.daysList(): List<Int> = daysOfWeek.csvToList().mapNotNull { it.toIntOrNull() }

/** Pre-parsed habit metadata so loops over hundreds of days do zero regex, CSV, or ZoneId work. */
class ParsedHabit(
    val habit: HabitEntity,
    val created: LocalDate,
    val pausedUntil: LocalDate?,
    val endDate: LocalDate?,
    val hasSpecificDays: Boolean,
    val daysMask: Int
)

fun parseHabit(habit: HabitEntity, zone: ZoneId = ZoneId.systemDefault()): ParsedHabit {
    val created = Instant.ofEpochMilli(habit.createdAtMs).atZone(zone).toLocalDate()
    val pausedUntil = if (habit.isPaused) parseLocalDateOrNull(habit.pausedUntil) else null
    val endDate = if (habit.isTemporary) parseLocalDateOrNull(habit.endDate) else null
    val days = habit.daysList()
    var mask = 0
    for (d in days) {
        if (d in 0..6) mask = mask or (1 shl d)
    }
    return ParsedHabit(habit, created, pausedUntil, endDate, days.isNotEmpty(), mask)
}

fun parseHabits(habits: List<HabitEntity>, zone: ZoneId = ZoneId.systemDefault()): List<ParsedHabit> =
    habits.map { parseHabit(it, zone) }

/** Indexed completions by habitId -> set of ISO date strings (avoids "id|date" allocations). */
class CompletionIndex(
    val byHabit: Map<String, Set<String>>,
    val allDates: Set<String>
) {
    fun isDone(habitId: String, dateStr: String): Boolean = byHabit[habitId]?.contains(dateStr) == true
    fun countFor(habitId: String): Int = byHabit[habitId]?.size ?: 0
}

fun buildCompletionIndex(completions: List<CompletionEntity>): CompletionIndex {
    if (completions.isEmpty()) return CompletionIndex(emptyMap(), emptySet())
    val byHabit = HashMap<String, HashSet<String>>()
    val allDates = HashSet<String>()
    for (c in completions) {
        byHabit.getOrPut(c.habitId) { HashSet() }.add(c.date)
        allDates.add(c.date)
    }
    return CompletionIndex(byHabit, allDates)
}

fun isPausedOn(p: ParsedHabit, date: LocalDate): Boolean {
    if (!p.habit.isPaused) return false
    val until = p.pausedUntil ?: return true
    return !date.isAfter(until)
}

fun isExpiredOn(p: ParsedHabit, date: LocalDate): Boolean {
    if (!p.habit.isTemporary || p.habit.endDate.isNullOrBlank()) return false
    val end = p.endDate ?: return false
    return date.isAfter(end)
}

/** Port of isHabitActiveOnDateString: current flags apply to every date (web quirk kept). */
fun isActiveOn(p: ParsedHabit, date: LocalDate): Boolean {
    if (p.habit.isDeleted) return false
    if (date.isBefore(p.created)) return false
    if (isPausedOn(p, date)) return false
    if (isExpiredOn(p, date)) return false
    if (!p.hasSpecificDays) return true
    return (p.daysMask and (1 shl date.sun0Weekday())) != 0
}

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

fun isActiveOn(habit: HabitEntity, date: LocalDate): Boolean = isActiveOn(parseHabit(habit), date)

fun scheduleText(habit: HabitEntity): String {
    val days = habit.daysList()
    if (days.isEmpty()) return "Every day"
    val sorted = days.sortedWith(compareBy { WEEKDAY_ORDER_MON.indexOf(it) })
    return sorted.joinToString(", ") { WEEKDAY_SHORT_SUN[it] }
}

fun completedKeys(completions: List<CompletionEntity>): Set<String> {
    if (completions.isEmpty()) return emptySet()
    val out = HashSet<String>(completions.size * 2)
    for (c in completions) out.add("${c.habitId}|${c.date}")
    return out
}

fun isCompletedOn(completed: Set<String>, habitId: String, date: LocalDate): Boolean =
    completed.contains("$habitId|${date.toDateStr()}")

/** Exact port of calculateHabitStreak (365 iterations, first-day grace). */
fun currentStreak(
    p: ParsedHabit,
    done: Set<String>?,
    reference: LocalDate = todayLocal()
): Int {
    if (p.habit.isDeleted) return 0
    if (isPausedOn(p, reference)) return 0
    if (isExpiredOn(p, reference)) return 0
    if (done.isNullOrEmpty()) return 0
    var cursor = reference
    var streak = 0
    var firstDay = true
    repeat(365) {
        if (cursor.isBefore(p.created)) return streak
        if (isActiveOn(p, cursor)) {
            if (done.contains(cursor.toDateStr())) streak++
            else if (!firstDay) return streak
        }
        firstDay = false
        cursor = cursor.minusDays(1)
    }
    return streak
}

fun currentStreak(
    habit: HabitEntity,
    completions: List<CompletionEntity>,
    reference: LocalDate = todayLocal()
): Int {
    val done = HashSet<String>()
    for (c in completions) if (c.habitId == habit.id) done.add(c.date)
    return currentStreak(parseHabit(habit), done, reference)
}

/** Exact port of calculateBestHabitStreak. */
fun bestStreak(
    p: ParsedHabit,
    done: Set<String>?,
    currentDate: LocalDate = todayLocal()
): Int {
    if (p.habit.isDeleted || done.isNullOrEmpty()) return 0
    val earliestCompletion = done.minOrNull() ?: return 0
    val earliest = if (p.created.toDateStr() < earliestCompletion) p.created else parseLocalDateOrNull(earliestCompletion) ?: p.created
    val lookbackLimit = currentDate.minusDays(1825)
    val startDate = if (earliest.isBefore(lookbackLimit)) lookbackLimit else earliest
    val totalDays = diffDays(currentDate, startDate)
    if (totalDays < 0) return 0
    var best = 0
    var current = 0
    for (offset in 0..totalDays) {
        val date = startDate.plusDays(offset.toLong())
        if (!isActiveOn(p, date)) continue
        if (done.contains(date.toDateStr())) {
            current++
            best = max(best, current)
        } else current = 0
    }
    return best
}

fun bestStreak(
    habit: HabitEntity,
    completions: List<CompletionEntity>,
    currentDate: LocalDate = todayLocal()
): Int {
    val done = HashSet<String>()
    for (c in completions) if (c.habitId == habit.id) done.add(c.date)
    return bestStreak(parseHabit(habit), done, currentDate)
}

/** Port of getPerfectDaysCount: distinct completion dates ∪ {today}, ≥1 active & all done. */
fun perfectDaysCount(
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    today: LocalDate = todayLocal()
): Int {
    if (parsedHabits.isEmpty()) return 0
    val todayStr = today.toDateStr()
    val dates = if (index.allDates.contains(todayStr)) index.allDates else index.allDates + todayStr
    var count = 0
    for (d in dates) {
        val date = parseLocalDateOrNull(d) ?: continue
        var activeCount = 0
        var allDone = true
        for (p in parsedHabits) {
            if (!isActiveOn(p, date)) continue
            activeCount++
            if (!index.isDone(p.habit.id, d)) {
                allDone = false
                break
            }
        }
        if (activeCount > 0 && allDone) count++
    }
    return count
}

fun perfectDaysCount(
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    today: LocalDate = todayLocal()
): Int = perfectDaysCount(parseHabits(habits), buildCompletionIndex(completions), today)

fun completionRatePercent(
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    date: LocalDate = todayLocal()
): Int {
    val dateStr = date.toDateStr()
    var active = 0
    var done = 0
    for (p in parsedHabits) {
        if (!isActiveOn(p, date)) continue
        active++
        if (index.isDone(p.habit.id, dateStr)) done++
    }
    if (active == 0) return 0
    return (done * 100f / active).roundToInt()
}

fun completionRatePercent(
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    date: LocalDate = todayLocal()
): Int = completionRatePercent(parseHabits(habits), buildCompletionIndex(completions), date)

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
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    today: LocalDate = todayLocal()
): GoalMetrics {
    val totalDays = goalTotalDays(goal)
    val status = goalStatus(goal, today)
    val start = parseLocalDateOrNull(goal.startDate) ?: today
    val end = parseLocalDateOrNull(goal.endDate) ?: today
    val idSet = linkedHabitIds.toHashSet()
    val linkedParsed = parsedHabits.filter { !it.habit.isDeleted && idSet.contains(it.habit.id) }
    val pausedParsed = ArrayList<ParsedHabit>()
    val activeLinked = ArrayList<ParsedHabit>()
    for (p in linkedParsed) {
        if (isPausedOn(p, today)) pausedParsed.add(p) else activeLinked.add(p)
    }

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

    val referenceDate = when (status) {
        GoalStatus.COMPLETED -> end
        GoalStatus.UPCOMING -> start
        GoalStatus.ACTIVE -> today
    }
    val refDateStr = referenceDate.toDateStr()
    var dailyTarget = 0
    var dailyCompleted = 0
    for (p in activeLinked) {
        if (isActiveOn(p, referenceDate)) {
            dailyTarget++
            if (index.isDone(p.habit.id, refDateStr)) dailyCompleted++
        }
    }
    val dailyPercent = if (dailyTarget > 0) (dailyCompleted * 100f / dailyTarget).roundToInt() else 0

    val lastCountedDate: LocalDate? = if (status == GoalStatus.UPCOMING) null else if (today.isBefore(end)) today else end

    var completedActions = 0
    val cells = ArrayList<GoalDayCell>(totalDays.coerceAtLeast(0))
    for (offset in 0 until totalDays) {
        val date = start.plusDays(offset.toLong())
        val dateStr = date.toDateStr()
        var target = 0
        var doneForDay = 0
        for (p in activeLinked) {
            if (isActiveOn(p, date)) {
                target++
                if (index.isDone(p.habit.id, dateStr)) doneForDay++
            }
        }
        if (lastCountedDate != null && !date.isAfter(lastCountedDate)) completedActions += doneForDay
        cells.add(
            GoalDayCell(
                date = date,
                completed = doneForDay,
                target = target,
                percent = if (target > 0) (doneForDay * 100f / target).roundToInt() else 0,
                isToday = date == today,
                isFuture = date.isAfter(today)
            )
        )
    }
    val totalTargetActions = totalDays * activeLinked.size
    val overallPercent = if (totalTargetActions > 0) (completedActions * 100f / totalTargetActions).roundToInt() else 0
    val expected = daysElapsed * activeLinked.size
    val pacePercent = if (expected > 0) (completedActions * 100f / expected).roundToInt() else 0

    return GoalMetrics(
        totalDays, status, daysElapsed, daysRemaining, daysUntilStart,
        linkedParsed.map { it.habit }, pausedParsed.map { it.habit },
        dailyTarget, dailyCompleted, dailyPercent, completedActions, totalTargetActions,
        overallPercent, pacePercent, cells
    )
}

fun goalMetrics(
    goal: GoalEntity,
    linkedHabitIds: List<String>,
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    today: LocalDate = todayLocal()
): GoalMetrics = goalMetrics(goal, linkedHabitIds, parseHabits(habits), buildCompletionIndex(completions), today)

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

fun dayStats(parsedHabits: List<ParsedHabit>, index: CompletionIndex, date: LocalDate, habitId: String? = null): DayStats {
    val dateStr = date.toDateStr()
    var active = 0
    var done = 0
    for (p in parsedHabits) {
        if (p.habit.isDeleted) continue
        if (habitId != null && p.habit.id != habitId) continue
        if (!isActiveOn(p, date)) continue
        active++
        if (index.isDone(p.habit.id, dateStr)) done++
    }
    if (active == 0) return DayStats(date, 0, 0, 0, false)
    return DayStats(date, active, done, (done * 100f / active).roundToInt(), true)
}

fun dayStats(habits: List<HabitEntity>, completions: List<CompletionEntity>, date: LocalDate, habitId: String? = null): DayStats =
    dayStats(parseHabits(habits), buildCompletionIndex(completions), date, habitId)

fun dailyStats(
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    start: LocalDate,
    end: LocalDate,
    habitId: String? = null
): List<DayStats> {
    val total = diffDays(end, start)
    if (total < 0) return emptyList()
    val filtered = if (habitId == null) parsedHabits.filter { !it.habit.isDeleted }
    else parsedHabits.filter { !it.habit.isDeleted && it.habit.id == habitId }
    if (filtered.isEmpty()) {
        return (0..total).map { DayStats(start.plusDays(it.toLong()), 0, 0, 0, false) }
    }
    val out = ArrayList<DayStats>(total + 1)
    for (offset in 0..total) {
        val date = start.plusDays(offset.toLong())
        val dateStr = date.toDateStr()
        var active = 0
        var done = 0
        for (p in filtered) {
            if (!isActiveOn(p, date)) continue
            active++
            if (index.isDone(p.habit.id, dateStr)) done++
        }
        if (active == 0) out.add(DayStats(date, 0, 0, 0, false))
        else out.add(DayStats(date, active, done, (done * 100f / active).roundToInt(), true))
    }
    return out
}

fun dailyStats(habits: List<HabitEntity>, completions: List<CompletionEntity>, start: LocalDate, end: LocalDate, habitId: String? = null): List<DayStats> =
    dailyStats(parseHabits(habits), buildCompletionIndex(completions), start, end, habitId)

fun summarize(days: List<DayStats>): RangeSummary {
    var activeDays = 0
    var totalCompleted = 0
    var percentSum = 0
    var best: DayStats? = null
    for (d in days) {
        if (!d.hasData) continue
        activeDays++
        totalCompleted += d.completed
        percentSum += d.percent
        if (best == null || d.percent > best.percent) best = d
    }
    val avg = if (activeDays > 0) (percentSum / activeDays.toFloat()).roundToInt() else 0
    return RangeSummary(days, activeDays, totalCompleted, avg, best)
}

data class RhythmDay(val day: Int, val label: String, val shortLabel: String, val percent: Int, val trackedDays: Int, val hasData: Boolean)

data class WeeklyRhythm(val days: List<RhythmDay>, val bestDay: RhythmDay?, val quietestDay: RhythmDay?, val weekendAverage: Int?, val weekdayAverage: Int?, val trackedDays: Int)

fun weeklyRhythm(parsedHabits: List<ParsedHabit>, index: CompletionIndex, days: Int = 30, today: LocalDate = todayLocal()): WeeklyRhythm {
    val stats = dailyStats(parsedHabits, index, today.minusDays((days - 1).toLong()), today)
    val totArr = IntArray(7)
    val cntArr = IntArray(7)
    for (d in stats) {
        if (!d.hasData) continue
        val dow = d.date.sun0Weekday()
        totArr[dow] += d.percent
        cntArr[dow]++
    }
    val rhythm = WEEKDAY_ORDER_MON.map { day ->
        val tot = totArr[day]
        val cnt = cntArr[day]
        RhythmDay(day, WEEKDAY_LABELS_SUN[day], WEEKDAY_SHORT_SUN[day], if (cnt > 0) (tot / cnt.toFloat()).roundToInt() else 0, cnt, cnt > 0)
    }
    var best: RhythmDay? = null
    var quiet: RhythmDay? = null
    var trackedCount = 0
    for (r in rhythm) {
        if (!r.hasData) continue
        trackedCount++
        if (best == null || r.percent > best.percent) best = r
        if (quiet == null || r.percent < quiet.percent) quiet = r
    }
    fun avg(isWeekend: Boolean): Int? {
        var sum = 0
        var n = 0
        for (r in rhythm) {
            if (!r.hasData) continue
            val we = r.day == 0 || r.day == 6
            if (we == isWeekend) { sum += r.percent; n++ }
        }
        return if (n == 0) null else (sum / n.toFloat()).roundToInt()
    }
    return WeeklyRhythm(rhythm, best, quiet, avg(true), avg(false), trackedCount)
}

fun weeklyRhythm(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 30, today: LocalDate = todayLocal()): WeeklyRhythm =
    weeklyRhythm(parseHabits(habits), buildCompletionIndex(completions), days, today)

data class HabitDot(val date: LocalDate, val scheduled: Boolean, val completed: Boolean)

fun habitDots(p: ParsedHabit, done: Set<String>?, days: Int = 30, today: LocalDate = todayLocal()): List<HabitDot> {
    val start = today.minusDays((days - 1).toLong())
    val out = ArrayList<HabitDot>(days)
    for (i in 0 until days) {
        val date = start.plusDays(i.toLong())
        val scheduled = isActiveOn(p, date)
        val completed = scheduled && done != null && done.contains(date.toDateStr())
        out.add(HabitDot(date, scheduled, completed))
    }
    return out
}

fun habitDots(habit: HabitEntity, completions: List<CompletionEntity>, days: Int = 30, today: LocalDate = todayLocal()): List<HabitDot> {
    val done = HashSet<String>()
    for (c in completions) if (c.habitId == habit.id) done.add(c.date)
    return habitDots(parseHabit(habit), done, days, today)
}

data class HabitPairing(val habitA: HabitEntity, val habitB: HabitEntity, val sharedDays: Int, val togetherDays: Int, val rate: Int)

fun habitPairings(
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    days: Int = 60,
    today: LocalDate = todayLocal(),
    limit: Int = 3
): List<HabitPairing> {
    val active = parsedHabits.filter { !it.habit.isDeleted }
    if (active.size < 2) return emptyList()
    val start = today.minusDays((days - 1).toLong())
    val dates = Array(days) { start.plusDays(it.toLong()) }
    val dateStrs = Array(days) { dates[it].toDateStr() }
    val activeFlags = Array(active.size) { h -> BooleanArray(days) { d -> isActiveOn(active[h], dates[d]) } }
    val doneFlags = Array(active.size) { h ->
        val set = index.byHabit[active[h].habit.id]
        BooleanArray(days) { d -> set != null && set.contains(dateStrs[d]) }
    }
    val out = mutableListOf<HabitPairing>()
    for (i in active.indices) for (j in i + 1 until active.size) {
        var shared = 0; var together = 0
        val ai = activeFlags[i]; val aj = activeFlags[j]
        val di = doneFlags[i]; val dj = doneFlags[j]
        for (d in 0 until days) {
            if (!ai[d] || !aj[d]) continue
            shared++
            if (di[d] && dj[d]) together++
        }
        if (shared < 7 || together == 0) continue
        out.add(HabitPairing(active[i].habit, active[j].habit, shared, together, (together * 100f / shared).roundToInt()))
    }
    return out.sortedWith(compareByDescending<HabitPairing> { it.rate }.thenByDescending { it.togetherDays }).take(limit)
}

fun habitPairings(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 60, today: LocalDate = todayLocal(), limit: Int = 3): List<HabitPairing> =
    habitPairings(parseHabits(habits), buildCompletionIndex(completions), days, today, limit)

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
    var sum1 = 0.0; var sum2 = 0.0
    var sum1Sq = 0.0; var sum2Sq = 0.0
    var sumProd = 0.0
    for (i in 0 until n) {
        val x = a[i]; val y = b[i]
        sum1 += x; sum2 += y
        sum1Sq += x * x; sum2Sq += y * y
        sumProd += x * y
    }
    val numerator = sumProd - (sum1 * sum2) / n
    val denominator = sqrt((sum1Sq - sum1 * sum1 / n) * (sum2Sq - sum2 * sum2 / n))
    if (denominator == 0.0) return 0.0
    return (numerator / denominator).coerceIn(-1.0, 1.0)
}

/** Binary series per habit over [days] ending today: 1 if scheduled & completed else 0; null if never scheduled. */
fun habitSeries(p: ParsedHabit, done: Set<String>?, days: Int, today: LocalDate = todayLocal()): List<Double>? {
    val start = today.minusDays((days - 1).toLong())
    var anyScheduled = false
    val series = ArrayList<Double>(days)
    for (i in 0 until days) {
        val date = start.plusDays(i.toLong())
        val scheduled = isActiveOn(p, date)
        if (scheduled) anyScheduled = true
        series.add(if (scheduled && done != null && done.contains(date.toDateStr())) 1.0 else 0.0)
    }
    return if (anyScheduled) series else null
}

fun habitSeries(habit: HabitEntity, completions: List<CompletionEntity>, days: Int, today: LocalDate = todayLocal()): List<Double>? {
    val done = HashSet<String>()
    for (c in completions) if (c.habitId == habit.id) done.add(c.date)
    return habitSeries(parseHabit(habit), done, days, today)
}

data class CorrelationPair(val a: HabitEntity, val b: HabitEntity, val r: Double)

/** All pairs sorted by |r| desc (web dead-code behaviour: matrix + top list). */
fun habitCorrelations(
    parsedHabits: List<ParsedHabit>,
    index: CompletionIndex,
    days: Int = 60,
    today: LocalDate = todayLocal()
): List<CorrelationPair> {
    val active = parsedHabits.filter { !it.habit.isDeleted }
    val series = active.mapNotNull { p -> habitSeries(p, index.byHabit[p.habit.id], days, today)?.let { p.habit to it } }
    val out = mutableListOf<CorrelationPair>()
    for (i in series.indices) for (j in i + 1 until series.size) {
        out.add(CorrelationPair(series[i].first, series[j].first, pearson(series[i].second, series[j].second)))
    }
    return out.sortedByDescending { kotlin.math.abs(it.r) }
}

fun habitCorrelations(habits: List<HabitEntity>, completions: List<CompletionEntity>, days: Int = 60, today: LocalDate = todayLocal()): List<CorrelationPair> =
    habitCorrelations(parseHabits(habits), buildCompletionIndex(completions), days, today)

val HABIT_COLORS = listOf(
    "#3B82F6" to "Blue", "#EF4444" to "Red", "#10B981" to "Green", "#F59E0B" to "Yellow",
    "#8B5CF6" to "Purple", "#EC4899" to "Pink", "#06B6D4" to "Cyan", "#84CC16" to "Lime",
    "#F97316" to "Orange", "#6366F1" to "Indigo", "#14B8A6" to "Teal", "#A855F7" to "Violet"
)
