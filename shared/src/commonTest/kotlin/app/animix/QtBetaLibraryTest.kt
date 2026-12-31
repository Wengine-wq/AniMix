package app.animix

import app.animix.core.AppJson
import app.animix.data.library.LibraryData
import app.animix.data.library.LibraryEntry
import app.animix.data.library.ListStatus
import app.animix.data.library.QtBetaLibrary
import app.animix.model.Anime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QtBetaLibraryTest {
    @Test fun overlaysQtEditsAndKeepsNewerPositionAndListChanges() = runTest {
        val source = QtBetaLibrary("unused")
        val old = LibraryData(entries = mapOf(
            "s21" to LibraryEntry(Anime.placeholder(21), status = ListStatus.Watching, updatedAt = 30,
                episodePositions = mapOf("1" to 40_000L, "2" to 8_000L), positionUpdatedAt = mapOf("1" to 50, "2" to 5)),
        ))
        val changes = AppJson.decodeFromString<QtBetaLibrary.Changes>("""
            {"version":1,"profile":{"name":"Бета"},"entries":{
              "s21":{"status":"Planned","updatedAt":20,"positions":{"1":{"ms":9000,"time":40},"2":{"ms":0,"time":10}}},
              "y1512":{"favorite":true,"updatedAt":60},"s30":{"favorite":true,"updatedAt":60},
              "s21x":{"favorite":true,"updatedAt":60}},
             "releases":{"y1512":{"anime_id":1512,"title":"Ван-Пис"},
              "s30":{"anime_id":1512,"remote_ids":{"shikimori_id":21},"title":"Другой тайтл"}}}
        """.trimIndent())
        val current = source.merge(old, changes)
        val existing = current.entries.getValue("s21")
        assertEquals(ListStatus.Watching, existing.status)
        assertEquals(mapOf("1" to 40_000L), existing.episodePositions)
        assertEquals(10L, existing.positionUpdatedAt["2"])
        assertTrue(current.entries.getValue("y1512").favorite)
        assertNull(current.entries["s30"])
        assertEquals("Бета", current.profile.name)
    }
}
