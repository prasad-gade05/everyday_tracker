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
        fun fromKey(key: String?): MoodRating = entries.firstOrNull { it.key == key } ?: NEUTRAL
        fun fromNumeric(n: Int): MoodRating = entries.firstOrNull { it.numeric == n.coerceIn(0, 6) } ?: NEUTRAL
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
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US))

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

/** Pixy basic view: current picks first, then top-20 most-used, then the basic set (max 36). */
fun basicEmotionKeys(picks: List<String>, allItems: List<MoodItemEntity>): List<String> {
    val counts = emotionCounts(allItems)
    val top20 = counts.entries.sortedByDescending { it.value }.take(20).map { it.key }
    val basic = ENABLED_EMOTIONS.filter { it.basic }.map { it.key }
    val merged = (picks + top20 + basic).distinct()
    return merged.filter { EMOTION_BY_KEY.containsKey(it) }.take(36)
}

fun emotionCounts(items: List<MoodItemEntity>): Map<String, Int> =
    items.flatMap { it.emotionKeys() }.groupingBy { it }.eachCount()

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
        val avg = its.map { MoodRating.fromKey(it.rating).numeric }.average()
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
    val dates = items.map { it.date }.toSet()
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
    return items.count { it.dateTimeMs in from..nowMs } >= 7
}

fun dailyMoodSeries(items: List<MoodItemEntity>, days: Int, end: LocalDate = LocalDate.now()): List<Pair<LocalDate, Double?>> {
    val byDate = items.groupBy { it.date }
    val start = end.minusDays((days - 1).toLong())
    return (0 until days).map { i ->
        val d = start.plusDays(i.toLong())
        val avg = byDate[d.toDateStr()]?.map { MoodRating.fromKey(it.rating).numeric }?.average()
        d to avg
    }
}

fun wordCount(text: String): Int = text.trim().split(Regex("""\s+""")).count { it.isNotBlank() }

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
    val inMonth = items.filter { parseLocalDateOrNull(it.date)?.let { d -> d.year == ym.year && d.monthValue == ym.monthValue } == true }
    val daysInMonth = ym.lengthOfMonth().toDouble()
    val elapsedDays = if (ym == java.time.YearMonth.now()) LocalDate.now().dayOfMonth.coerceAtLeast(1).toDouble() else daysInMonth
    val denom = elapsedDays
    val tagAttachments = inMonth.sumOf { tagIdsByItem[it.id]?.size ?: 0 }
    val words = inMonth.sumOf { wordCount(it.message) }
    val counts = MoodRating.entries.associate { it.numeric to inMonth.count { r -> MoodRating.fromKey(r.rating).numeric == it.numeric } }
    val tagCounts = inMonth.flatMap { tagIdsByItem[it.id].orEmpty() }.groupingBy { it }.eachCount()
    val tagById = tags.associateBy { it.id }
    val mostTags = tagCounts.entries.sortedByDescending { it.value }.take(5).mapNotNull { (id, c) -> tagById[id]?.let { it to c } }
    val mostEmotions = emotionCounts(inMonth).entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    val days = groupByDay(inMonth, emptyMap())
    val pos = days.count { val a = it.ratingAvg; a != null && a >= 4.0 }
    val neg = days.count { val a = it.ratingAvg; a != null && a < 3.0 }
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
    val days = groupByDay(items.filter { parseLocalDateOrNull(it.date)?.year == year }, emptyMap())
    if (days.size < 40) return emptyList()
    val tagById = tags.associateBy { it.id }
    val rows = mutableListOf<PatternRow>()
    fun deltaFor(name: String, dayHas: (MoodDay) -> Boolean) {
        val withVals = days.filter { dayHas(it) }.mapNotNull { it.ratingAvg }
        val withoutVals = days.filter { !dayHas(it) }.mapNotNull { it.ratingAvg }
        if (withVals.isEmpty() || withoutVals.isEmpty()) return
        rows += PatternRow(name, withVals.average() - withoutVals.average(), withVals.size, withoutVals.size)
    }
    val usedTagIds = days.flatMap { d -> d.items.flatMap { tagIdsByItem[it.id].orEmpty() } }.toSet()
    for (tid in usedTagIds) {
        val name = tagById[tid]?.title ?: continue
        deltaFor(name) { day -> day.items.any { tagIdsByItem[it.id].orEmpty().contains(tid) } }
    }
    val usedCats = usedTagIds.mapNotNull { tagById[it]?.categoryId }.filter { it != "general" }.toSet()
    for (cat in usedCats) {
        val catName = "$cat tags"
        deltaFor(catName) { day ->
            day.items.any { item -> tagIdsByItem[item.id].orEmpty().any { tagById[it]?.categoryId == cat } }
        }
    }
    return rows.sortedByDescending { abs(it.delta) }.take(8)
}

fun personPatternDeltas(
    items: List<MoodItemEntity>,
    personIdsByItem: Map<String, List<String>>,
    people: List<PersonEntity>,
    year: Int
): List<PatternRow> {
    val days = groupByDay(items.filter { parseLocalDateOrNull(it.date)?.year == year }, emptyMap())
    val byId = people.associateBy { it.id }
    val counts = items.flatMap { personIdsByItem[it.id].orEmpty() }.groupingBy { it }.eachCount()
    val rows = mutableListOf<PatternRow>()
    for ((pid, count) in counts) {
        if (count < 5) continue
        val name = byId[pid]?.name ?: continue
        val withVals = days.filter { d -> d.items.any { personIdsByItem[it.id].orEmpty().contains(pid) } }.mapNotNull { it.ratingAvg }
        val withoutVals = days.filter { d -> d.items.none { personIdsByItem[it.id].orEmpty().contains(pid) } }.mapNotNull { it.ratingAvg }
        if (withVals.isEmpty() || withoutVals.isEmpty()) continue
        rows += PatternRow(name, withVals.average() - withoutVals.average(), withVals.size, withoutVals.size)
    }
    if (rows.count { abs(it.delta) >= 0.5 } == 0 && counts.keys.count { it.let { c -> (counts[c] ?: 0) >= 5 } } < 4) return emptyList()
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

/**
 * Derives once-per-day sleep quality from tracked sleeps ending on [entryDate].
 *
 * Scoring model aligned with National Sleep Foundation (NSF) adult guidance
 * (18–64 years: 7–9 h recommended; 6 h or 10 h may be appropriate; <6 h or >10 h not recommended)
 * and standard sleep-health metrics: duration adequacy, sleep regularity
 * (consistency vs own median bedtime), sleep continuity (wake count), and an
 * efficiency proxy (since the tracker records time-in-bed rather than EEG-measured
 * sleep, true sleep-efficiency = TST/TIB cannot be computed without latency data).
 *
 * Total possible = 100 points. Components that are unavailable (e.g. not enough
 * prior nights for a baseline) are excluded and the score is renormalised to 100.
 *
 * Returns null when nothing was tracked for [entryDate].
 */
fun deriveSleepQuality(entryDate: LocalDate, sleeps: List<SleepEntity>): DerivedSleep? {
    fun mainSleepFor(date: LocalDate): SleepEntity? {
        val windowStart = date.minusDays(1).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val windowEnd = date.atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return sleeps.filter { it.stopMs > windowStart && it.startMs < windowEnd }
            .maxByOrNull { minOf(it.stopMs, windowEnd) - maxOf(it.startMs, windowStart) }
    }
    val main = mainSleepFor(entryDate) ?: return null
    val durationMs = main.lengthMs.coerceAtLeast(0)
    val durationH = durationMs / 3600_000.0

    // ── 1. Duration adequacy (0–40 pts) ──
    // NSF: 7–9 h recommended; 6 h / 10 h may be appropriate; <6 h / >10 h not recommended.
    val durationPts = when {
        durationH in 7.0..9.0 -> 40.0                       // recommended band: full marks
        durationH in 6.0..<7.0 -> 40.0 - 6.0 * (7.0 - durationH)   // 6–7 h: linear taper
        durationH in 9.0..10.0 -> 40.0 - 6.0 * (durationH - 9.0)   // 9–10 h: linear taper
        else -> 12.0                                         // <6 h or >10 h: floor
    }.coerceIn(0.0, 40.0)

    // ── 2. Sleep regularity / consistency (0–30 pts) ──
    // Compare tonight's onset vs the median onset of up to 13 prior nights.
    // 15-minute grace band; −1 pt per 5 min beyond grace; wraps at midnight.
    val priorOnsets = (1..13).mapNotNull { mainSleepFor(entryDate.minusDays(it.toLong())) }
        .map { Instant.ofEpochMilli(it.startMs).atZone(ZoneId.systemDefault()).toLocalTime().let { t -> t.hour * 60 + t.minute } }
        .sorted()
    val consistencyPts: Double? = if (priorOnsets.size >= 3) {
        val median = priorOnsets[priorOnsets.size / 2]
        val onset = Instant.ofEpochMilli(main.startMs).atZone(ZoneId.systemDefault()).toLocalTime()
        val onsetMin = onset.hour * 60 + onset.minute
        var diff = abs(onsetMin - median)
        if (diff > 12 * 60) diff = 24 * 60 - diff // wrap around midnight
        if (diff <= 15) 30.0 else (30.0 - (diff - 15) / 5.0).coerceAtLeast(0.0)
    } else null

    // ── 3. Sleep continuity (0–20 pts) ──
    // Each recorded wake-up costs 2 pts; 0–1 wakes = full marks.
    val continuityPts = (20.0 - 2.0 * main.wakes).coerceAtLeast(0.0)

    // ── 4. Efficiency proxy (0–10 pts) ──
    // True efficiency = TST / TIB requires sleep-onset latency; we record TIB only.
    // Use duration reasonableness as a proxy: 6.5–9.5 h = full marks.
    val efficiencyPts = when {
        durationH in 6.5..9.5 -> 10.0
        else -> 4.0
    }.coerceIn(0.0, 10.0)

    // ── Aggregate (renormalise to 100 when a component is missing) ──
    val components = mutableListOf<Pair<Double, Double>>()
    components += durationPts to 40.0
    consistencyPts?.let { components += it to 30.0 }
    components += continuityPts to 20.0
    components += efficiencyPts to 10.0

    val possible = components.sumOf { it.second }
    val earned = components.sumOf { it.first }
    val score = if (possible > 0) (earned / possible * 100).roundToInt() else 0

    val quality = when {
        score >= 90 -> SleepQuality.VERY_GOOD
        score >= 75 -> SleepQuality.GOOD
        score >= 55 -> SleepQuality.NEUTRAL
        score >= 35 -> SleepQuality.BAD
        else -> SleepQuality.VERY_BAD
    }
    return DerivedSleep(quality, score, durationMs, main.wakes, durationPts, consistencyPts, continuityPts, efficiencyPts)
}

fun sleepQualityByDate(sleeps: List<SleepEntity>): Map<String, SleepQuality> {
    if (sleeps.isEmpty()) return emptyMap()
    val dates = sleeps.map { Instant.ofEpochMilli(it.stopMs).atZone(ZoneId.systemDefault()).toLocalDate() }.toSet() +
        sleeps.map { Instant.ofEpochMilli(it.startMs).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1) }
    return dates.mapNotNull { d -> deriveSleepQuality(d, sleeps)?.let { d.toDateStr() to it.quality } }.toMap()
}

/** Cross-module insight: average mood after long (>=7h) vs short (<6h) nights. */
fun moodVsSleep(items: List<MoodItemEntity>, sleeps: List<SleepEntity>): Pair<Double?, Double?> {
    val longMoods = mutableListOf<Int>(); val shortMoods = mutableListOf<Int>()
    val byDate = items.groupBy { it.date }
    for ((ds, dayItems) in byDate) {
        val date = parseLocalDateOrNull(ds) ?: continue
        val derived = deriveSleepQuality(date, sleeps) ?: continue
        val avg = dayItems.map { MoodRating.fromKey(it.rating).numeric }.average()
        when {
            derived.durationMs >= 7 * 3600_000L -> longMoods += avg.roundToInt()
            derived.durationMs < 6 * 3600_000L -> shortMoods += avg.roundToInt()
        }
    }
    val longAvg = if (longMoods.size >= 7) longMoods.average() else null
    val shortAvg = if (shortMoods.size >= 7) shortMoods.average() else null
    return longAvg to shortAvg
}

fun fmtMonthYear(ym: java.time.YearMonth): String =
    ym.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))

fun fmtDayShort(d: LocalDate): String = fmtLocal(d, "MMM d")
