package com.everydaytracker.app.mood

import com.everydaytracker.app.data.MoodItemEntity
import com.everydaytracker.app.data.PersonEntity
import com.everydaytracker.app.data.SleepEntity
import com.everydaytracker.app.data.TagEntity
import com.everydaytracker.app.data.csvToList
import com.everydaytracker.app.habits.fmtLocal
import com.everydaytracker.app.habits.parseLocalDateOrNull
import com.everydaytracker.app.habits.toDateStr
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- ratings & sleep quality

enum class MoodRating(val key: String, val numeric: Int, val label: String) {
    EXTREMELY_GOOD("extremely_good", 6, "Excellent"),
    VERY_GOOD("very_good", 5, "Very Good"),
    GOOD("good", 4, "Good"),
    NEUTRAL("neutral", 3, "Neutral"),
    BAD("bad", 2, "Not so good"),
    VERY_BAD("very_bad", 1, "Very Bad"),
    EXTREMELY_BAD("extremely_bad", 0, "Terrible");

    companion object {
        private val byKey = entries.associateBy { it.key }
        private val byNumeric = entries.associateBy { it.numeric }
        fun fromKey(key: String?): MoodRating = (if (key != null) byKey[key] else null) ?: NEUTRAL
        fun fromNumeric(n: Int): MoodRating = byNumeric[n.coerceIn(0, 6)] ?: NEUTRAL
    }
}

/** Pixy sleep-quality scale 0-4 (derived from the sleep tracker, never asked in the logger). */
enum class SleepQuality(val key: String, val numeric: Int, val label: String) {
    VERY_GOOD("very_good", 4, "Very good"),
    GOOD("good", 3, "Good"),
    NEUTRAL("neutral", 2, "Neutral"),
    BAD("bad", 1, "Bad"),
    VERY_BAD("very_bad", 0, "Very bad");

    companion object {
        fun fromNumeric(n: Int): SleepQuality = entries.firstOrNull { it.numeric == n.coerceIn(0, 4) } ?: NEUTRAL
    }
}

enum class MenstruationFlow(val key: String, val label: String) {
    NONE("none", "None"), SPOTTING("spotting", "Spotting"), LIGHT("light", "Light"),
    MEDIUM("medium", "Medium"), HEAVY("heavy", "Heavy");

    companion object {
        fun fromKey(key: String?): MenstruationFlow? = entries.firstOrNull { it.key == key }
    }
}

private val FMT_DATE_TIME = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
private val FMT_MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

fun timeOfDayLabel(dateTimeMs: Long): String {
    val hour = Instant.ofEpochMilli(dateTimeMs).atZone(ZoneId.systemDefault()).hour
    return when (hour) {
        in 5..11 -> "Morning"
        in 12..14 -> "Midday"
        in 15..17 -> "Afternoon"
        in 18..21 -> "Evening"
        else -> "Night"
    }
}

fun fmtDateTime(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(FMT_DATE_TIME)

fun MoodItemEntity.emotionKeys(): List<String> = emotions.csvToList()
fun MoodItemEntity.localDate(): LocalDate = parseLocalDateOrNull(date) ?: LocalDate.now()
fun MoodItemEntity.localDateTime(): LocalDateTime =
    Instant.ofEpochMilli(dateTimeMs).atZone(ZoneId.systemDefault()).toLocalDateTime()

// ---------------------------------------------------------------- emotions (Pixy's 72 enabled)

enum class EmotionCategory(val label: String) {
    VERY_GOOD("Very good"), GOOD("Good"), NEUTRAL("Neutral"), BAD("Bad"), VERY_BAD("Very bad")
}

data class EmotionDef(val key: String, val category: EmotionCategory, val basic: Boolean) {
    val label: String get() = if (key == "fomo") "FOMO" else key.replaceFirstChar { it.uppercase() }
}

private fun e(key: String, cat: EmotionCategory, basic: Boolean = false) = EmotionDef(key, cat, basic)

val ENABLED_EMOTIONS: List<EmotionDef> = listOf(
    // very_good (13)
    e("energized", EmotionCategory.VERY_GOOD, true), e("enthusiastic", EmotionCategory.VERY_GOOD),
    e("excited", EmotionCategory.VERY_GOOD, true), e("focused", EmotionCategory.VERY_GOOD),
    e("happy", EmotionCategory.VERY_GOOD, true), e("hopeful", EmotionCategory.VERY_GOOD, true),
    e("inspired", EmotionCategory.VERY_GOOD, true), e("optimistic", EmotionCategory.VERY_GOOD),
    e("productive", EmotionCategory.VERY_GOOD), e("proud", EmotionCategory.VERY_GOOD, true),
    e("loved", EmotionCategory.VERY_GOOD, true), e("relieved", EmotionCategory.VERY_GOOD, true),
    e("satisfied", EmotionCategory.VERY_GOOD),
    // good (15)
    e("impassioned", EmotionCategory.GOOD), e("accepted", EmotionCategory.GOOD),
    e("appreciated", EmotionCategory.GOOD), e("balanced", EmotionCategory.GOOD, true),
    e("calm", EmotionCategory.GOOD, true), e("comfortable", EmotionCategory.GOOD),
    e("compassionate", EmotionCategory.GOOD), e("connected", EmotionCategory.GOOD),
    e("content", EmotionCategory.GOOD, true), e("good", EmotionCategory.GOOD),
    e("grateful", EmotionCategory.GOOD, true), e("heard", EmotionCategory.GOOD),
    e("supported", EmotionCategory.GOOD), e("brave", EmotionCategory.GOOD),
    e("motivated", EmotionCategory.GOOD, true),
    // neutral (12)
    e("surprised", EmotionCategory.NEUTRAL, true), e("confused", EmotionCategory.NEUTRAL, true),
    e("hyper", EmotionCategory.NEUTRAL), e("irritated", EmotionCategory.NEUTRAL),
    e("overwhelmed", EmotionCategory.NEUTRAL, true), e("fragile", EmotionCategory.NEUTRAL),
    e("thankful", EmotionCategory.NEUTRAL), e("bored", EmotionCategory.NEUTRAL, true),
    e("meh", EmotionCategory.NEUTRAL), e("tired", EmotionCategory.NEUTRAL, true),
    e("vulnerable", EmotionCategory.NEUTRAL), e("desire", EmotionCategory.NEUTRAL),
    // bad (16)
    e("stressed", EmotionCategory.BAD, true), e("uneasy", EmotionCategory.BAD),
    e("worried", EmotionCategory.BAD, true), e("alienated", EmotionCategory.BAD),
    e("ashamed", EmotionCategory.BAD), e("depressed", EmotionCategory.BAD),
    e("disappointed", EmotionCategory.BAD, true), e("exhausted", EmotionCategory.BAD),
    e("hopeless", EmotionCategory.BAD, true), e("insecure", EmotionCategory.BAD),
    e("lonely", EmotionCategory.BAD, true), e("pessimistic", EmotionCategory.BAD),
    e("fearful", EmotionCategory.BAD), e("unmotivated", EmotionCategory.BAD),
    e("awkward", EmotionCategory.BAD), e("impatient", EmotionCategory.BAD),
    // very_bad (16)
    e("angry", EmotionCategory.VERY_BAD, true), e("annoyed", EmotionCategory.VERY_BAD, true),
    e("anxious", EmotionCategory.VERY_BAD), e("concerned", EmotionCategory.VERY_BAD),
    e("embarrassed", EmotionCategory.VERY_BAD), e("fomo", EmotionCategory.VERY_BAD),
    e("frustrated", EmotionCategory.VERY_BAD, true), e("nervous", EmotionCategory.VERY_BAD, true),
    e("pressured", EmotionCategory.VERY_BAD), e("restless", EmotionCategory.VERY_BAD),
    e("sad", EmotionCategory.VERY_BAD, true), e("grieved", EmotionCategory.VERY_BAD),
    e("rejected", EmotionCategory.VERY_BAD), e("weak", EmotionCategory.VERY_BAD, true),
    e("distracted", EmotionCategory.VERY_BAD), e("guilty", EmotionCategory.VERY_BAD, true)
)

val EMOTION_BY_KEY: Map<String, EmotionDef> = ENABLED_EMOTIONS.associateBy { it.key }
private val BASIC_EMOTION_KEYS: List<String> = ENABLED_EMOTIONS.filter { it.basic }.map { it.key }

/** Pixy basic view: current picks first, then top-20 most-used, then the basic set (max 36). */
fun basicEmotionKeys(picks: List<String>, allItems: List<MoodItemEntity>): List<String> {
    val counts = emotionCounts(allItems)
    val top20 = counts.entries.sortedByDescending { it.value }.take(20).map { it.key }
    val merged = (picks + top20 + BASIC_EMOTION_KEYS).distinct()
    return merged.filter { EMOTION_BY_KEY.containsKey(it) }.take(36)
}

fun emotionCounts(items: List<MoodItemEntity>): Map<String, Int> {
    val counts = HashMap<String, Int>()
    for (item in items) {
        if (item.emotions.isBlank()) continue
        for (k in item.emotionKeys()) {
            counts[k] = (counts[k] ?: 0) + 1
        }
    }
    return counts
}

// ---------------------------------------------------------------- day aggregation & filters

data class MoodDay(
    val date: LocalDate,
    val items: List<MoodItemEntity>,
    val ratingAvg: Double?,
    val sleepQualityAvg: Double?
) {
    val avgRating: MoodRating? get() = ratingAvg?.let { MoodRating.fromNumeric(it.roundToInt()) }
}

fun groupByDay(items: List<MoodItemEntity>, sleepQualityByDate: Map<String, SleepQuality>): List<MoodDay> =
    items.groupBy { it.date }.map { (ds, its) ->
        val date = parseLocalDateOrNull(ds) ?: LocalDate.now()
        var sum = 0
        for (it in its) sum += MoodRating.fromKey(it.rating).numeric
        val avg = sum.toDouble() / its.size
        MoodDay(date, its.sortedBy { it.dateTimeMs }, avg, sleepQualityByDate[ds]?.numeric?.toDouble())
    }.sortedBy { it.date }

data class MoodFilter(
    val text: String = "",
    val ratings: Set<Int> = emptySet(), // numeric 0..6
    val tagIds: Set<String> = emptySet(), // AND
    val personIds: Set<String> = emptySet() // OR
) {
    val activeCount: Int get() =
        (if (text.isNotBlank()) 1 else 0) + ratings.size + tagIds.size + personIds.size
    val isActive: Boolean get() = activeCount > 0
}

fun itemMatchesFilter(
    item: MoodItemEntity,
    tagIdsForItem: Set<String>,
    personIdsForItem: Set<String>,
    filter: MoodFilter
): Boolean {
    if (filter.text.isNotBlank() && !item.message.contains(filter.text.trim(), ignoreCase = true)) return false
    if (filter.ratings.isNotEmpty() && !filter.ratings.contains(MoodRating.fromKey(item.rating).numeric)) return false
    if (filter.tagIds.isNotEmpty() && !tagIdsForItem.containsAll(filter.tagIds)) return false
    if (filter.personIds.isNotEmpty() && personIdsForItem.none { filter.personIds.contains(it) }) return false
    return true
}

// ---------------------------------------------------------------- streaks (computed by Pixy, surfaced here)

fun currentMoodStreak(items: List<MoodItemEntity>, today: LocalDate = LocalDate.now()): Int {
    if (items.isEmpty()) return 0
    val dates = HashSet<String>(items.size * 2)
    for (item in items) dates.add(item.date)
    if (!dates.contains(today.toDateStr())) return 0
    var streak = 0
    var cursor = today
    while (dates.contains(cursor.toDateStr())) {
        streak++
        cursor = cursor.minusDays(1)
    }
    return streak
}

fun longestMoodStreak(items: List<MoodItemEntity>): Int {
    if (items.isEmpty()) return 0
    val dates = items.mapNotNull { parseLocalDateOrNull(it.date) }.distinct().sorted()
    if (dates.isEmpty()) return 0
    var best = 1; var run = 1
    for (i in 1 until dates.size) {
        if (dates[i] == dates[i - 1].plusDays(1)) {
            run++
            if (run > best) best = run
        } else run = 1
    }
    return best
}

// ---------------------------------------------------------------- statistics helpers

fun highlightsUnlocked(items: List<MoodItemEntity>, nowMs: Long = System.currentTimeMillis()): Boolean {
    val from = nowMs - 14L * 24 * 3600 * 1000
    var count = 0
    for (it in items) {
        if (it.dateTimeMs in from..nowMs) {
            count++
            if (count >= 7) return true
        }
    }
    return false
}

fun dailyMoodSeries(items: List<MoodItemEntity>, days: Int, end: LocalDate = LocalDate.now()): List<Pair<LocalDate, Double?>> {
    val byDate = items.groupBy { it.date }
    val start = end.minusDays((days - 1).toLong())
    return (0 until days).map { i ->
        val d = start.plusDays(i.toLong())
        val list = byDate[d.toDateStr()]
        val avg = if (list.isNullOrEmpty()) null else {
            var sum = 0
            for (it in list) sum += MoodRating.fromKey(it.rating).numeric
            sum.toDouble() / list.size
        }
        d to avg
    }
}

private val WHITESPACE_REGEX = Regex("""\s+""")

fun wordCount(text: String): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    return trimmed.split(WHITESPACE_REGEX).size
}

data class MonthReport(
    val yearMonth: java.time.YearMonth,
    val entries: Int,
    val entriesPerDay: Double,
    val tagsUsed: Int,
    val tagsPerDay: Double,
    val words: Int,
    val wordsPerDay: Double,
    val moodCounts: Map<Int, Int>,
    val mostUsedTags: List<Pair<TagEntity, Int>>,
    val mostUsedEmotions: List<Pair<String, Int>>,
    val positiveDays: Int,
    val negativeDays: Int
)

fun monthReport(
    ym: java.time.YearMonth,
    items: List<MoodItemEntity>,
    tagIdsByItem: Map<String, List<String>>,
    tags: List<TagEntity>
): MonthReport {
    val prefix = "${ym.year}-%02d-".format(ym.monthValue)
    val inMonth = items.filter { it.date.startsWith(prefix) }
    val daysInMonth = ym.lengthOfMonth().toDouble()
    val elapsedDays = if (ym == java.time.YearMonth.now()) LocalDate.now().dayOfMonth.coerceAtLeast(1).toDouble() else daysInMonth
    val denom = elapsedDays

    var tagAttachments = 0
    var words = 0
    val moodCountsArr = IntArray(7)
    val tagCounts = HashMap<String, Int>()
    for (item in inMonth) {
        val tids = tagIdsByItem[item.id]
        if (tids != null) {
            tagAttachments += tids.size
            for (tid in tids) tagCounts[tid] = (tagCounts[tid] ?: 0) + 1
        }
        words += wordCount(item.message)
        moodCountsArr[MoodRating.fromKey(item.rating).numeric]++
    }
    val counts = MoodRating.entries.associate { it.numeric to moodCountsArr[it.numeric] }
    val tagById = tags.associateBy { it.id }
    val mostTags = tagCounts.entries.sortedByDescending { it.value }.take(5).mapNotNull { (id, c) -> tagById[id]?.let { it to c } }
    val mostEmotions = emotionCounts(inMonth).entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    val days = groupByDay(inMonth, emptyMap())
    var pos = 0; var neg = 0
    for (d in days) {
        val a = d.ratingAvg ?: continue
        if (a >= 4.0) pos++ else if (a < 3.0) neg++
    }
    return MonthReport(ym, inMonth.size, inMonth.size / denom, tagAttachments, tagAttachments / denom, words, words / denom, counts, mostTags, mostEmotions, pos, neg)
}

data class PatternRow(val name: String, val delta: Double, val withCount: Int, val withoutCount: Int)

/** Recap "what moves your mood": mood delta for days with vs without a tag/category. */
fun moodPatternDeltas(
    items: List<MoodItemEntity>,
    tagIdsByItem: Map<String, List<String>>,
    tags: List<TagEntity>,
    year: Int
): List<PatternRow> {
    val prefix = "$year-"
    val days = groupByDay(items.filter { it.date.startsWith(prefix) }, emptyMap())
    if (days.size < 40) return emptyList()
    val tagById = tags.associateBy { it.id }

    // Precompute per-day avg and tag/category sets once.
    val totalDays = days.size
    var totalSum = 0.0
    var totalCount = 0
    val dayAvgs = DoubleArray(totalDays)
    val dayHasAvg = BooleanArray(totalDays)
    val tagWithSum = HashMap<String, Double>()
    val tagWithCnt = HashMap<String, Int>()
    val catWithSum = HashMap<String, Double>()
    val catWithCnt = HashMap<String, Int>()

    for (i in 0 until totalDays) {
        val avg = days[i].ratingAvg ?: continue
        dayAvgs[i] = avg
        dayHasAvg[i] = true
        totalSum += avg
        totalCount++

        val dayTags = HashSet<String>()
        val dayCats = HashSet<String>()
        for (item in days[i].items) {
            val tids = tagIdsByItem[item.id] ?: continue
            for (tid in tids) {
                dayTags.add(tid)
                val cat = tagById[tid]?.categoryId
                if (cat != null && cat != "general") dayCats.add(cat)
            }
        }
        for (tid in dayTags) {
            tagWithSum[tid] = (tagWithSum[tid] ?: 0.0) + avg
            tagWithCnt[tid] = (tagWithCnt[tid] ?: 0) + 1
        }
        for (cat in dayCats) {
            catWithSum[cat] = (catWithSum[cat] ?: 0.0) + avg
            catWithCnt[cat] = (catWithCnt[cat] ?: 0) + 1
        }
    }

    val rows = mutableListOf<PatternRow>()
    for ((tid, withCnt) in tagWithCnt) {
        val name = tagById[tid]?.title ?: continue
        val withoutCnt = totalCount - withCnt
        if (withCnt == 0 || withoutCnt == 0) continue
        val withSum = tagWithSum[tid] ?: 0.0
        val delta = (withSum / withCnt) - ((totalSum - withSum) / withoutCnt)
        rows.add(PatternRow(name, delta, withCnt, withoutCnt))
    }
    for ((cat, withCnt) in catWithCnt) {
        val withoutCnt = totalCount - withCnt
        if (withCnt == 0 || withoutCnt == 0) continue
        val withSum = catWithSum[cat] ?: 0.0
        val delta = (withSum / withCnt) - ((totalSum - withSum) / withoutCnt)
        rows.add(PatternRow("$cat tags", delta, withCnt, withoutCnt))
    }
    return rows.sortedByDescending { abs(it.delta) }.take(8)
}

fun personPatternDeltas(
    items: List<MoodItemEntity>,
    personIdsByItem: Map<String, List<String>>,
    people: List<PersonEntity>,
    year: Int
): List<PatternRow> {
    val prefix = "$year-"
    val days = groupByDay(items.filter { it.date.startsWith(prefix) }, emptyMap())
    val byId = people.associateBy { it.id }
    val counts = HashMap<String, Int>()
    for (item in items) {
        val pids = personIdsByItem[item.id] ?: continue
        for (pid in pids) counts[pid] = (counts[pid] ?: 0) + 1
    }

    var totalSum = 0.0
    var totalCount = 0
    val personWithSum = HashMap<String, Double>()
    val personWithCnt = HashMap<String, Int>()
    for (day in days) {
        val avg = day.ratingAvg ?: continue
        totalSum += avg
        totalCount++
        val dayPeople = HashSet<String>()
        for (item in day.items) {
            val pids = personIdsByItem[item.id] ?: continue
            for (pid in pids) dayPeople.add(pid)
        }
        for (pid in dayPeople) {
            personWithSum[pid] = (personWithSum[pid] ?: 0.0) + avg
            personWithCnt[pid] = (personWithCnt[pid] ?: 0) + 1
        }
    }

    val rows = mutableListOf<PatternRow>()
    var eligiblePeople = 0
    for ((pid, count) in counts) {
        if (count < 5) continue
        eligiblePeople++
        val name = byId[pid]?.name ?: continue
        val withCnt = personWithCnt[pid] ?: 0
        val withoutCnt = totalCount - withCnt
        if (withCnt == 0 || withoutCnt == 0) continue
        val withSum = personWithSum[pid] ?: 0.0
        val delta = (withSum / withCnt) - ((totalSum - withSum) / withoutCnt)
        rows.add(PatternRow(name, delta, withCnt, withoutCnt))
    }
    if (rows.count { abs(it.delta) >= 0.5 } == 0 && eligiblePeople < 4) return emptyList()
    return rows.sortedByDescending { abs(it.delta) }
}

// ---------------------------------------------------------------- sleep -> mood derivation (scientific sleep quality)

data class DerivedSleep(
    val quality: SleepQuality,
    val score: Int,
    val durationMs: Long,
    val wakes: Int,
    val durationPts: Double,
    val consistencyPts: Double?,
    val continuityPts: Double,
    val efficiencyPts: Double
)

internal class IndexedSleep(
    val sleep: SleepEntity,
    val onsetMin: Int
)

/**
 * O(S) bucketed index over SleepEntity rows so deriving sleep quality across hundreds
 * of days runs in O(S + D) instead of O(D * 14 * S).
 */
class SleepIndex internal constructor(
    private val zone: ZoneId,
    private val byDay: Map<Long, List<IndexedSleep>>,
    private val overflow: List<IndexedSleep>
) {
    private val mainCache = HashMap<LocalDate, IndexedSleep?>()

    internal fun mainSleepFor(date: LocalDate): IndexedSleep? {
        if (mainCache.containsKey(date)) return mainCache[date]
        val windowStart = date.minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val windowEnd = date.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val dayKey = date.toEpochDay()
        var best: IndexedSleep? = null
        var bestOverlap = -1L

        fun check(entry: IndexedSleep) {
            val s = entry.sleep
            if (s.stopMs <= windowStart || s.startMs >= windowEnd) return
            val overlap = minOf(s.stopMs, windowEnd) - maxOf(s.startMs, windowStart)
            if (overlap > bestOverlap) {
                bestOverlap = overlap
                best = entry
            }
        }

        byDay[dayKey]?.forEach(::check)
        if (overflow.isNotEmpty()) overflow.forEach(::check)
        mainCache[date] = best
        return best
    }

    val candidateDates: Set<LocalDate>
        get() {
            val out = HashSet<LocalDate>(byDay.size * 2)
            for (epochDay in byDay.keys) out.add(LocalDate.ofEpochDay(epochDay))
            return out
        }
}

fun buildSleepIndex(sleeps: List<SleepEntity>, zone: ZoneId = ZoneId.systemDefault()): SleepIndex {
    if (sleeps.isEmpty()) return SleepIndex(zone, emptyMap(), emptyList())
    val byDay = HashMap<Long, MutableList<IndexedSleep>>()
    val overflow = mutableListOf<IndexedSleep>()
    for (sleep in sleeps) {
        val startZdt = Instant.ofEpochMilli(sleep.startMs).atZone(zone)
        val stopZdt = Instant.ofEpochMilli(sleep.stopMs).atZone(zone)
        val entry = IndexedSleep(sleep, startZdt.hour * 60 + startZdt.minute)
        val startDay = startZdt.toLocalDate().toEpochDay()
        val stopDay = stopZdt.toLocalDate().toEpochDay()
        // A sleep overlaps [date-1 18:00, date 18:00) only for date in startDay..(stopDay + 1).
        if (stopDay - startDay > 31) {
            overflow.add(entry)
        } else {
            for (d in startDay..(stopDay + 1)) {
                byDay.getOrPut(d) { mutableListOf() }.add(entry)
            }
        }
    }
    return SleepIndex(zone, byDay, overflow)
}

fun deriveSleepQuality(entryDate: LocalDate, index: SleepIndex): DerivedSleep? {
    val main = index.mainSleepFor(entryDate) ?: return null
    val durationMs = main.sleep.lengthMs.coerceAtLeast(0)
    val durationH = durationMs / 3600_000.0

    // ── 1. Duration adequacy (0–40 pts) ──
    val durationPts = when {
        durationH in 7.0..9.0 -> 40.0
        durationH in 6.0..<7.0 -> 40.0 - 6.0 * (7.0 - durationH)
        durationH in 9.0..10.0 -> 40.0 - 6.0 * (durationH - 9.0)
        else -> 12.0
    }.coerceIn(0.0, 40.0)

    // ── 2. Sleep regularity / consistency (0–30 pts) ──
    val priorOnsets = IntArray(13)
    var priorCount = 0
    for (i in 1..13) {
        val p = index.mainSleepFor(entryDate.minusDays(i.toLong())) ?: continue
        priorOnsets[priorCount++] = p.onsetMin
    }
    val consistencyPts: Double? = if (priorCount >= 3) {
        priorOnsets.sort(0, priorCount)
        val median = priorOnsets[priorCount / 2]
        var diff = abs(main.onsetMin - median)
        if (diff > 12 * 60) diff = 24 * 60 - diff
        if (diff <= 15) 30.0 else (30.0 - (diff - 15) / 5.0).coerceAtLeast(0.0)
    } else null

    // ── 3. Sleep continuity (0–20 pts) ──
    val continuityPts = (20.0 - 2.0 * main.sleep.wakes).coerceAtLeast(0.0)

    // ── 4. Efficiency proxy (0–10 pts) ──
    val efficiencyPts = if (durationH in 6.5..9.5) 10.0 else 4.0

    // ── Aggregate (renormalise to 100 when a component is missing) ──
    var possible = 40.0 + 20.0 + 10.0
    var earned = durationPts + continuityPts + efficiencyPts
    if (consistencyPts != null) {
        possible += 30.0
        earned += consistencyPts
    }
    val score = if (possible > 0) (earned / possible * 100).roundToInt() else 0

    val quality = when {
        score >= 90 -> SleepQuality.VERY_GOOD
        score >= 75 -> SleepQuality.GOOD
        score >= 55 -> SleepQuality.NEUTRAL
        score >= 35 -> SleepQuality.BAD
        else -> SleepQuality.VERY_BAD
    }
    return DerivedSleep(quality, score, durationMs, main.sleep.wakes, durationPts, consistencyPts, continuityPts, efficiencyPts)
}

/**
 * Derives once-per-day sleep quality from tracked sleeps ending on [entryDate].
 */
fun deriveSleepQuality(entryDate: LocalDate, sleeps: List<SleepEntity>): DerivedSleep? =
    deriveSleepQuality(entryDate, buildSleepIndex(sleeps))

fun sleepQualityByDate(sleeps: List<SleepEntity>): Map<String, SleepQuality> {
    if (sleeps.isEmpty()) return emptyMap()
    val zone = ZoneId.systemDefault()
    val index = buildSleepIndex(sleeps, zone)
    val dates = HashSet<LocalDate>(sleeps.size * 2)
    for (s in sleeps) {
        dates.add(Instant.ofEpochMilli(s.stopMs).atZone(zone).toLocalDate())
        dates.add(Instant.ofEpochMilli(s.startMs).atZone(zone).toLocalDate().plusDays(1))
    }
    val out = HashMap<String, SleepQuality>(dates.size * 2)
    for (d in dates) {
        val derived = deriveSleepQuality(d, index) ?: continue
        out[d.toDateStr()] = derived.quality
    }
    return out
}

/** Cross-module insight: average mood after long (>=7h) vs short (<6h) nights. */
fun moodVsSleep(items: List<MoodItemEntity>, sleeps: List<SleepEntity>): Pair<Double?, Double?> {
    if (items.isEmpty() || sleeps.isEmpty()) return null to null
    val index = buildSleepIndex(sleeps)
    var longSum = 0; var longCount = 0
    var shortSum = 0; var shortCount = 0
    val byDate = items.groupBy { it.date }
    for ((ds, dayItems) in byDate) {
        val date = parseLocalDateOrNull(ds) ?: continue
        val derived = deriveSleepQuality(date, index) ?: continue
        var s = 0
        for (it in dayItems) s += MoodRating.fromKey(it.rating).numeric
        val avgRounded = (s.toDouble() / dayItems.size).roundToInt()
        when {
            derived.durationMs >= 7 * 3600_000L -> { longSum += avgRounded; longCount++ }
            derived.durationMs < 6 * 3600_000L -> { shortSum += avgRounded; shortCount++ }
        }
    }
    val longAvg = if (longCount >= 7) longSum.toDouble() / longCount else null
    val shortAvg = if (shortCount >= 7) shortSum.toDouble() / shortCount else null
    return longAvg to shortAvg
}

fun fmtMonthYear(ym: java.time.YearMonth): String = ym.atDay(1).format(FMT_MONTH_YEAR)

fun fmtDayShort(d: LocalDate): String = fmtLocal(d, "MMM d")
