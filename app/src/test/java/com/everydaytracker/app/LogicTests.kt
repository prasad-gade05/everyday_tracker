package com.everydaytracker.app

import com.everydaytracker.app.backup.BackupManager
import com.everydaytracker.app.data.CompletionEntity
import com.everydaytracker.app.data.GoalEntity
import com.everydaytracker.app.data.HabitEntity
import com.everydaytracker.app.data.MoodItemEntity
import com.everydaytracker.app.data.SleepEntity
import com.everydaytracker.app.habits.bestStreak
import com.everydaytracker.app.habits.currentStreak
import com.everydaytracker.app.habits.goalMetrics
import com.everydaytracker.app.habits.isActiveOn
import com.everydaytracker.app.habits.pearson
import com.everydaytracker.app.habits.perfectDaysCount
import com.everydaytracker.app.habits.weeklyRhythm
import com.everydaytracker.app.mood.MoodRating
import com.everydaytracker.app.mood.currentMoodStreak
import com.everydaytracker.app.mood.deriveSleepQuality
import com.everydaytracker.app.mood.longestMoodStreak
import com.everydaytracker.app.mood.monthReport
import com.everydaytracker.app.sleep.cumulativeVariance
import com.everydaytracker.app.sleep.formatDuration
import com.everydaytracker.app.sleep.sleepDashboard
import com.everydaytracker.app.sleep.sleepDaySeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun msOf(d: LocalDate, hour: Int = 9): Long =
    d.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun habit(
    id: String = "h1",
    created: LocalDate = LocalDate.of(2026, 1, 1),
    days: String = "",
    paused: Boolean = false,
    pausedUntil: String? = null,
    temporary: Boolean = false,
    endDate: String? = null,
    deleted: Boolean = false
) = HabitEntity(
    id = id, name = "Habit $id", color = "#3B82F6", createdAtMs = msOf(created),
    daysOfWeek = days, isPaused = paused, pausedUntil = pausedUntil,
    isTemporary = temporary, endDate = endDate, isDeleted = deleted
)

private fun comp(habitId: String, d: LocalDate) = CompletionEntity(habitId = habitId, date = d.toString())

class HabitLogicTests {
    @Test fun activeEveryDay() {
        val h = habit()
        assertTrue(isActiveOn(h, LocalDate.of(2026, 1, 5)))
        assertFalse(isActiveOn(h, LocalDate.of(2025, 12, 31))) // before created
    }

    @Test fun weekdayOnly() {
        // 2026-01-05 is a Monday (sun0 = 1)
        val h = habit(days = "1")
        assertEquals(1, LocalDate.of(2026, 1, 5).dayOfWeek.value % 7)
        assertTrue(isActiveOn(h, LocalDate.of(2026, 1, 5)))
        assertFalse(isActiveOn(h, LocalDate.of(2026, 1, 6)))
    }

    @Test fun pausedRetroactive() {
        val h = habit(paused = true, pausedUntil = "2026-01-10")
        assertFalse(isActiveOn(h, LocalDate.of(2026, 1, 3))) // web quirk: applies to past too
        assertTrue(isActiveOn(h, LocalDate.of(2026, 1, 11)))
    }

    @Test fun temporaryExpiry() {
        val h = habit(temporary = true, endDate = "2026-01-07")
        assertTrue(isActiveOn(h, LocalDate.of(2026, 1, 7)))
        assertFalse(isActiveOn(h, LocalDate.of(2026, 1, 8)))
    }

    @Test fun streakTodayGrace() {
        val h = habit()
        val ref = LocalDate.of(2026, 1, 10)
        // Completed Jan 5..9, NOT Jan 10 (today unfinished) -> streak 5
        val comps = (5..9).map { comp("h1", LocalDate.of(2026, 1, it)) }
        assertEquals(5, currentStreak(h, comps, ref))
        // Miss Jan 9 as well -> first day grace only covers Jan 10, so streak 0
        val comps2 = (5..8).map { comp("h1", LocalDate.of(2026, 1, it)) }
        assertEquals(0, currentStreak(h, comps2, ref))
        // Complete today too -> 6
        assertEquals(6, currentStreak(h, comps + comp("h1", ref), ref))
    }

    @Test fun streakSkipsNonScheduled() {
        // Mondays only. Ref Monday Jan 12 2026; completed Mondays Jan 5 and Dec 29(bf created? created Jan1 -> Dec29 before created, use Jan 5 + Jan 12)
        val h = habit(days = "1")
        val ref = LocalDate.of(2026, 1, 12)
        val comps = listOf(comp("h1", LocalDate.of(2026, 1, 5)), comp("h1", LocalDate.of(2026, 1, 12)))
        assertEquals(2, currentStreak(h, comps, ref))
        // Best streak skips non-scheduled days without breaking
        val comps3 = listOf(comp("h1", LocalDate.of(2026, 1, 5)), comp("h1", LocalDate.of(2026, 1, 12)), comp("h1", LocalDate.of(2026, 1, 19)))
        assertEquals(3, bestStreak(h, comps3, LocalDate.of(2026, 1, 20)))
    }

    @Test fun perfectDays() {
        val h1 = habit("h1"); val h2 = habit("h2")
        val today = LocalDate.of(2026, 1, 10)
        val comps = listOf(
            comp("h1", LocalDate.of(2026, 1, 3)), comp("h2", LocalDate.of(2026, 1, 3)),
            comp("h1", LocalDate.of(2026, 1, 4))
        )
        // Jan 3 perfect; Jan 4 not; today (no completions) not perfect -> 1
        assertEquals(1, perfectDaysCount(listOf(h1, h2), comps, today))
    }

    @Test fun goalMathSpec() {
        val h = habit()
        val goal = GoalEntity(id = "g1", name = "G", color = "#10B981", startDate = "2026-01-01", endDate = "2026-01-10", createdAtMs = 0, updatedAtMs = 0)
        val today = LocalDate.of(2026, 1, 5)
        val comps = (1..3).map { comp("h1", LocalDate.of(2026, 1, it)) }
        val m = goalMetrics(goal, listOf("h1"), listOf(h), comps, today)
        assertEquals(10, m.totalDays)
        assertEquals(3, m.completedActions)
        assertEquals(10, m.totalTargetActions) // 10 days x 1 habit (spec denominator)
        assertEquals(30, m.overallPercent)
        assertEquals(5, m.daysElapsed)
        assertEquals(60, m.pacePercent) // 3 / (5 elapsed x 1)
    }

    @Test fun weeklyRhythmBuckets() {
        val h = habit(created = LocalDate.of(2025, 12, 1))
        val today = LocalDate.of(2026, 1, 12) // Monday
        val comps = (0..29).map { comp("h1", today.minusDays(it.toLong())) } // whole 30d rhythm window done
        val r = weeklyRhythm(listOf(h), comps, 30, today)
        assertTrue(r.days.all { it.percent == 100 })
        assertEquals(100, r.weekdayAverage)
        assertEquals(100, r.weekendAverage)
    }

    @Test fun pearsonKnown() {
        assertEquals(1.0, pearson(listOf(1.0, 2.0, 3.0), listOf(2.0, 4.0, 6.0)), 0.0001)
        assertEquals(-1.0, pearson(listOf(1.0, 2.0, 3.0), listOf(6.0, 4.0, 2.0)), 0.0001)
        assertEquals(0.0, pearson(listOf(1.0, 1.0, 1.0), listOf(1.0, 2.0, 3.0)), 0.0001)
        assertEquals(0.0, pearson(emptyList(), emptyList()), 0.0001)
    }
}

class MoodLogicTests {
    private fun item(date: LocalDate, rating: MoodRating, msg: String = "hello world today") =
        MoodItemEntity(date = date.toString(), dateTimeMs = msOf(date), rating = rating.key, message = msg, createdAtMs = msOf(date))

    @Test fun moodStreaks() {
        val today = LocalDate.now()
        val items = listOf(
            item(today, MoodRating.GOOD),
            item(today.minusDays(1), MoodRating.BAD),
            item(today.minusDays(2), MoodRating.NEUTRAL),
            item(today.minusDays(5), MoodRating.GOOD),
            item(today.minusDays(6), MoodRating.GOOD)
        )
        assertEquals(3, currentMoodStreak(items, today))
        assertEquals(3, longestMoodStreak(items))
        // No entry today -> current 0
        assertEquals(0, currentMoodStreak(items.drop(1), today))
    }

    @Test fun monthReportTiles() {
        val ym = java.time.YearMonth.of(2026, 1)
        val items = listOf(
            item(LocalDate.of(2026, 1, 2), MoodRating.GOOD, "one two three"),
            item(LocalDate.of(2026, 1, 3), MoodRating.BAD, "four five"),
            item(LocalDate.of(2026, 2, 1), MoodRating.GOOD) // next month excluded
        )
        val r = monthReport(ym, items, emptyMap(), emptyList())
        assertEquals(2, r.entries)
        assertEquals(5, r.words)
        assertEquals(1, r.moodCounts[MoodRating.GOOD.numeric])
        assertEquals(1, r.moodCounts[MoodRating.BAD.numeric])
        assertEquals(1, r.positiveDays)
        assertEquals(1, r.negativeDays)
    }

    @Test fun sleepDerivationBands() {
        fun sleep(start: LocalDateTime, hours: Double, wakes: Int = 0): SleepEntity {
            val s = start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            return SleepEntity(startMs = s, stopMs = s + (hours * 3600_000).toLong(), wakes = wakes)
        }
        val entry = LocalDate.of(2026, 1, 10)
        // Long consistent sleep: 23:00 -> 07:00 (8h), prior nights same onset
        val sleeps = (1..5).map { i ->
            val d = entry.minusDays(i.toLong())
            sleep(d.minusDays(1).atTime(23, 0), 8.0)
        } + sleep(entry.minusDays(1).atTime(23, 0), 8.0)
        val derived = deriveSleepQuality(entry, sleeps)
        assertNotNull(derived)
        assertTrue("expected high score, got ${derived!!.score}", derived.score >= 81)
        assertEquals(8 * 3600_000L, derived.durationMs)

        // Short sleep 3h, many wakes -> low quality (starts 02:00 on the wake morning)
        val short = listOf(sleep(entry.atTime(2, 0), 3.0, wakes = 6))
        val d2 = deriveSleepQuality(entry, short)
        assertNotNull(d2)
        assertTrue("expected low score, got ${d2!!.score}", d2.score < 61)

        // Nothing tracked -> null
        assertNull(deriveSleepQuality(entry, emptyList()))
    }
}

class SleepLogicTests {
    private fun sleepOn(d: LocalDate, hours: Double, rating: Int = 0, wakes: Int = 0): SleepEntity {
        val stop = d.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return SleepEntity(startMs = stop - (hours * 3600_000).toLong(), stopMs = stop, rating = rating, wakes = wakes)
    }

    @Test fun dashboardAverages() {
        val d1 = LocalDate.of(2026, 1, 1); val d2 = LocalDate.of(2026, 1, 2)
        val sleeps = listOf(sleepOn(d1, 8.0), sleepOn(d2, 6.0), sleepOn(d2, 2.0)) // d2 total 8h
        val dash = sleepDashboard(sleeps, 0L, useMedian = false, ignoreEmptyDays = true, periodDays = 7)
        assertEquals(3, dash.count)
        // average of individual durations = (8+6+2)/3 = 5h33m20s -> 5.333h in ms
        assertEquals((16 * 3600_000L) / 3, dash.averageSleepMs)
        // daily sums: d1=8h, d2=8h -> avg 8h
        assertEquals(8 * 3600_000L, dash.dailyAverageMs)
    }

    @Test fun medianDaily() {
        val base = LocalDate.of(2026, 1, 1)
        val sleeps = listOf(sleepOn(base, 6.0), sleepOn(base.plusDays(1), 8.0), sleepOn(base.plusDays(2), 10.0))
        val dash = sleepDashboard(sleeps, 0L, useMedian = true, ignoreEmptyDays = true, periodDays = 7)
        assertEquals(8 * 3600_000L, dash.dailyAverageMs)
    }

    @Test fun seriesAndVariance() {
        val base = LocalDate.of(2026, 1, 1)
        val sleeps = listOf(sleepOn(base, 8.0, rating = 4), sleepOn(base.plusDays(1), 6.0, rating = 2))
        val s = sleepDaySeries(sleeps, 8.0)
        assertEquals(listOf(8.0, 6.0), s.lengthHours)
        assertEquals(listOf(0.0, -2.0), s.deficit)
        assertEquals(listOf(0.0, -2.0), s.cumulativeDeficit)
        assertEquals(7.0, s.cumulativeAvgLength[1], 0.0001)
        // variance of [8,6] = 1.0
        assertEquals(1.0, cumulativeVariance(listOf(8.0, 6.0))[1], 0.0001)
        assertEquals(4.0, s.rating[0], 0.0001)
    }

    @Test fun formatting() {
        assertEquals("7:05", formatDuration(7 * 3600_000L + 5 * 60_000L, compact = true))
        assertEquals("7:05:09", formatDuration(7 * 3600_000L + 5 * 60_000L + 9000, compact = false))
        assertEquals("0:00", formatDuration(0, compact = true))
    }
}

class BackupTests {
    @Test fun parseUnifiedAndSanitize() {
        val json = """
        {
          "version": 1,
          "habits": [
            {"id":"h1","name":"  Run  ","color":"#EF4444","createdAt":"2026-01-01T09:00:00Z","daysOfWeek":[1,3,1,9]},
            {"id":"h2","name":"   ","createdAt":"2026-01-01T09:00:00Z"},
            {"name":"Read","createdAt":"not-a-date"}
          ],
          "completions": [
            {"id":"c1","habitId":"h1","date":"2026-01-02"},
            {"id":"c2","habitId":"h1","date":"2026-01-02"},
            {"id":"c3","habitId":"ghost","date":"2026-01-02"},
            {"id":"c4","habitId":"h1","date":"2026-02-30"}
          ],
          "goals": [
            {"id":"g1","name":"January","color":"#10B981","startDate":"2026-01-01","endDate":"2026-01-31","habitIds":["h1","ghost","h1"]},
            {"id":"g2","name":"  ","startDate":"2026-01-01","endDate":"2026-01-02","habitIds":[]}
          ],
          "moodItems": [
            {"id":"m1","date":"2026-01-02","dateTime":"2026-01-02T20:00:00Z","rating":"good","message":"hi","emotions":["happy","bogus"],"tags":[{"id":"t1"}],"people":[]},
            {"id":"m2","date":"2026-01-03","dateTime":"2026-01-03T20:00:00Z","rating":"nonsense","message":""}
          ],
          "tags": [
            {"id":"t1","title":"Family","color":"slate","categoryId":"general"},
            {"id":"t2","title":"  ","color":"red"}
          ],
          "tagCategories": [{"id":"general","title":"General"}],
          "people": [{"id":"p1","name":"Ana","role":"friend"}],
          "sleeps": [
            {"sid":1,"start":1000,"stop":2000,"rating":9,"comment":"ok","wakes":2},
            {"sid":2,"start":5000,"stop":4000}
          ]
        }
        """.trimIndent()
        val data = BackupManager.parse(json)
        // habits: h1 + Read (new id) = 2; blank dropped; days deduped/filtered to [1,3]
        assertEquals(2, data.habits.size)
        assertEquals("Run", data.habits[0].name)
        assertEquals("1,3", data.habits[0].daysOfWeek)
        // completions: only first valid deduped one
        assertEquals(1, data.completions.size)
        // goals: only January, links filtered+deduped to [h1]
        assertEquals(1, data.goals.size)
        assertEquals(1, data.goalLinks.size)
        // mood: 2 items; bad rating -> neutral; tag ref kept only for m1
        assertEquals(2, data.moodItems.size)
        assertEquals("neutral", data.moodItems[1].rating)
        assertEquals(1, data.moodItemTags.size)
        // tags: blank dropped
        assertEquals(1, data.tags.size)
        assertEquals(1, data.people.size)
        // sleeps: invalid dropped; rating clamped to 5
        assertEquals(1, data.sleeps.size)
        assertEquals(5, data.sleeps[0].rating)
    }

    @Test fun parseOffsetTimestamp() {
        // Regression: "+00:00" offsets must parse (Instant.parse alone rejects them).
        val json = """{"habits":[{"id":"h1","name":"Run","createdAt":"2026-01-01T00:30:00+00:00"}]}"""
        val data = BackupManager.parse(json)
        assertEquals(1, data.habits.size)
        val expected = java.time.OffsetDateTime.parse("2026-01-01T00:30:00+00:00").toInstant().toEpochMilli()
        assertEquals(expected, data.habits[0].createdAtMs)
    }

    @Test fun parsePixyShape() {
        val json = """
        {
          "version": 3,
          "items": [
            {"id":"m1","date":"2026-01-02","dateTime":"2026-01-02T21:00:00Z","rating":"very_good","message":"great","sleep":{"quality":"good"},"tags":[{"id":"t1"}],"people":[],"emotions":["happy"],"photos":[],"createdAt":"2026-01-02T21:00:00Z"}
          ],
          "tags": [{"id":"t1","title":"Friends","color":"orange"}],
          "people": [],
          "settings": {"scaleType":"ColorBrew-RdYlGn","reminderEnabled":true,"reminderTime":"21:30","steps":["rating","emotions","tags"],"tagCategories":[{"id":"general","title":"General"}]}
        }
        """.trimIndent()
        val data = BackupManager.parse(json)
        assertEquals(1, data.moodItems.size)
        assertEquals("very_good", data.moodItems[0].rating)
        assertEquals(1, data.moodItemTags.size)
        assertNotNull(data.settings)
        assertTrue(data.settings!!.moodReminderEnabled)
        assertEquals("21:30", data.settings!!.moodReminderTime)
        assertTrue(data.settings!!.enabledSteps.contains("emotions"))
        assertFalse(data.settings!!.enabledSteps.contains("rating"))
    }
}
