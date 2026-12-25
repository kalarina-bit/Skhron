package cc.skysparkle.skhron

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private val a = Place("a", title = "Бункер", type = "bunker", lat = 54.687, lon = 25.280, danger = 4, ownerId = "u1", updatedAt = 1)
    private val b = Place("b", title = "Коллектор", type = "drain", lat = 54.898, lon = 23.904, danger = 2, ownerId = "u2", updatedAt = 2, photos = listOf("p1"))

    @Test fun coordinates() {
        assertEquals(Point(54.6872, 25.2797), parsePoint("54.6872, 25.2797"))
        assertEquals(Point(54.6872, 25.2797), parsePoint("54,6872 25,2797"))
        assertEquals(Point(54.6872, 25.2797), parsePoint("54,6872, 25,2797"))
        assertEquals(Point(54.0, -25.5), parsePoint("N54.0° -25.5°"))
        assertNull(parsePoint("54.6"))
        assertNull(parsePoint("154.6, 25.2"))
        assertEquals("54.68720, 25.27970", Point(54.6872, 25.2797).text())
    }

    @Test fun serverAddress() {
        assertEquals("https://skhron.example.org", normalizeServer(" skhron.example.org/ "))
        assertEquals("http://192.168.50.25:8790", normalizeServer("192.168.50.25:8790"))
        assertEquals("http://medved:8790", normalizeServer("medved:8790"))
        assertEquals("http://x.org", normalizeServer("http://x.org"))
        assertNull(normalizeServer("  "))
    }

    @Test fun distanceAndFilter() {
        val vilnius = a.point
        assertEquals(91.0, distanceKm(vilnius, b.point), 2.0)
        val all = listOf(b, a)
        assertEquals(listOf(a, b), Filter().apply(all, vilnius, null))
        assertEquals(listOf(a), Filter(radiusKm = 50).apply(all, vilnius, null))
        assertEquals(listOf(b), Filter(maxDanger = 3).apply(all, null, null))
        assertEquals(listOf(b), Filter(mine = true).apply(all, null, "u2"))
        assertEquals(listOf(a), Filter(query = "бунк").apply(all, null, null))
    }

    @Test fun localChangesOverServerCopy() {
        val s = Saved(
            synced = listOf(a, b), drafts = mapOf("b" to b.copy(title = "Новое", photos = emptyList()), "c" to a.copy(id = "c")), deleted = setOf("a"),
            favorites = mapOf("b" to true), photoUploads = listOf(PhotoUpload("p2", "b")), commentUploads = listOf(CommentUpload("x", "b", "сухо", 0)),
        )
        val places = s.places()
        assertEquals(setOf("b", "c"), places.map { it.id }.toSet())
        val edited = places.first { it.id == "b" }
        assertEquals("Новое", edited.title)
        assertEquals(listOf("p1", "p2"), edited.photos)
        assertTrue(edited.favorite)
        assertEquals(1, edited.comments)
        assertEquals(4, s.pendingCount)
    }

    @Test fun gpxIsEscaped() = assertTrue("<name>&lt;A &amp; B&gt;</name>" in gpx(listOf(a.copy(title = "<A & B>"))))
}
