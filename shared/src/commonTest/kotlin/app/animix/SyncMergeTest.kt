package app.animix

import app.animix.data.account.*
import app.animix.data.achievements.AchievementState
import app.animix.data.library.*
import app.animix.model.Anime
import kotlin.test.*

class SyncMergeTest {
    @Test fun stalePositionsCannotReplaceNewerProgressOrClearOtherEpisodes() {
        val anime = Anime.placeholder(123).copy(title = "Тайтл")
        val initial = LibraryEntry(anime, episodePositions = mapOf("1" to 60_000L), updatedAt = 100,
            positionUpdatedAt = mapOf("1" to 100L))
        val local = initial.copy(episodePositions = mapOf("1" to 90_000L, "2" to 30_000L),
            positionUpdatedAt = mapOf("1" to 200L, "2" to 200L), updatedAt = 200)
        val remote = initial.copy(favorite = true, updatedAt = 900,
            episodePositions = mapOf("1" to 60_000L, "3" to 40_000L), positionUpdatedAt = mapOf("1" to 100L, "3" to 300L))
        fun data(entry: LibraryEntry) = LibraryData(entries = mapOf(anime.key to entry))
        val merged = mergeLibrary(data(initial), data(local), data(remote)).entries.getValue(anime.key)
        assertEquals(mapOf("1" to 90_000L, "2" to 30_000L, "3" to 40_000L), merged.episodePositions)
        assertTrue(merged.favorite)
        val cleared = local.copy(episodePositions = mapOf("2" to 30_000L), positionUpdatedAt = local.positionUpdatedAt + ("1" to 400L))
        val after = mergeLibrary(data(initial), data(cleared), data(remote)).entries.getValue(anime.key)
        assertNull(after.episodePositions["1"])
        assertEquals(400L, after.positionUpdatedAt["1"])
        val legacy = initial.copy(positionUpdatedAt = emptyMap(), updatedAt = 999)
        assertEquals(90_000L, mergeLibrary(data(initial), data(local), data(legacy)).entries.getValue(anime.key).episodePositions["1"])
    }

    @Test fun staleEntryWithoutViewingCannotEraseMeasuredCoverage() {
        val anime = Anime.placeholder(124).copy(title = "Тайтл")
        val local = LibraryEntry(anime, viewing = mapOf("1" to EpisodeViewing(100_000, listOf(ViewedRange(0, 40_000)))))
        val remote = LibraryEntry(anime, favorite = true)
        val merged = mergeLibrary(LibraryData(), LibraryData(entries = mapOf(anime.key to local)),
            LibraryData(entries = mapOf(anime.key to remote))).entries.getValue(anime.key)
        assertEquals(local.viewing, merged.viewing)
    }
    @Test fun earnedAndHistoricalAwardsKeepTheirSourceAndEarliestDates() {
        val first = AchievementState(unlocked = mapOf("one" to 20), historical = mapOf("two" to 10), sets = mapOf("search" to setOf("a")))
        val second = AchievementState(unlocked = mapOf("one" to 30), historical = mapOf("two" to 5), sets = mapOf("search" to setOf("b")))
        val merged = mergeAwards(first, second)
        assertEquals(mapOf("one" to 20L), merged.unlocked)
        assertEquals(mapOf("two" to 5L), merged.historical)
        assertEquals(setOf("a", "b"), merged.sets["search"])
        assertEquals(merged, mergeAwards(merged, second))
    }
    @Test fun deviceCountersConvergeAndAggregateWithoutReplayingDeltas() {
        val initial = SyncUsage(mapOf(10L to 30), mapOf(2026 to YearUsage(hours = listOf(30) + List(23) { 0 }, firstPlayed = mapOf("s21" to 10), longestSessionSeconds = 30)))
        val later = SyncUsage(mapOf(10L to 45), mapOf(2026 to YearUsage(hours = listOf(45) + List(23) { 0 }, firstPlayed = mapOf("s21" to 10), longestSessionSeconds = 45)))
        val own = usageDelta(later, initial, initial)
        assertEquals(45, own.days[10L])
        assertEquals(45, own.years[2026]?.hours?.first())
        assertEquals(10, own.years[2026]?.firstPlayed?.get("s21"))
        assertEquals(own, usageUnion(initial, own))
        val sum = aggregateUsage(listOf(own, initial))
        assertEquals(75, sum.days[10L])
        assertEquals(75, sum.years[2026]?.hours?.first())
        assertEquals(45, sum.years[2026]?.longestSessionSeconds)
        assertEquals(10, sum.years[2026]?.firstPlayed?.get("s21"))
    }
}
