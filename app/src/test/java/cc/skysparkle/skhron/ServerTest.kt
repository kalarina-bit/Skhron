package cc.skysparkle.skhron

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** The app against a real server. Needs SKHRON_API=http://localhost:8790 and an empty database. */
@RunWith(RobolectricTestRunner::class)
class ServerTest {
    private val url = System.getenv("SKHRON_API")

    private fun until(what: String, done: () -> Boolean) {
        repeat(200) { shadowOf(Looper.getMainLooper()).idle(); if (done()) return; Thread.sleep(25) }
        throw AssertionError("timed out: $what")
    }
    private fun <T> run(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.Main).async { block() }
        until("reply") { job.isCompleted }
        return job.getCompleted()
    }
    private fun AppModel.settled() = until("sync") { !syncing && saved.pendingCount == 0 }

    @Test fun wholeStory() {
        assumeTrue(url != null)
        val app = RuntimeEnvironment.getApplication() as App
        val m = AppModel(app)

        // Added before any server is set.
        val place = m.newPlace(Point(54.68, 25.28)).copy(title = "Убежище", hazards = listOf("water"))
        val shot = File(app.cacheDir, "in.png").apply { outputStream().use { Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val ids = run { m.importPhotos(listOf(Uri.fromFile(shot))) }
        m.savePlace(place, ids, emptyList())
        assertEquals(1, m.places.size)

        assertFalse(run { m.connect("localhost:1") })
        assertTrue(run { m.connect(url!!) })
        m.signedIn(run { m.api.register("Medved", "password1", "") })
        m.settled()
        assertTrue(m.user!!.admin)
        assertEquals(ids, m.saved.synced.single().photos)
        assertEquals("Medved", m.place(place.id)!!.ownerName)

        // An unchanged list isn't downloaded again.
        assertTrue(m.saved.etag.isNotEmpty())
        assertNull(run { m.api.places(m.saved.etag) })
        m.toggleFavorite(m.place(place.id)!!)
        m.addComment(place.id, "сухо")
        m.settled()
        m.sync(); m.settled()
        assertTrue(m.saved.synced.single().favorite)
        assertEquals(1, m.saved.synced.single().comments)
        assertEquals("сухо", run { m.api.comments(place.id) }.single().text)

        // Error codes map to messages.
        val wrong = run { runCatching { m.api.login("Medved", "nope") } }.exceptionOrNull() as ApiException
        assertEquals(R.string.err_bad_login, errorText(wrong.error))
        val noInvite = run { runCatching { m.api.register("Krot", "password1", "ZZZ") } }.exceptionOrNull() as ApiException
        assertEquals(R.string.err_bad_invite, errorText(noInvite.error))

        // State survives a restart; edits and deletes reach the server.
        until("save") { Store(app).load().synced.firstOrNull()?.favorite == true }
        val again = AppModel(app)
        again.settled()
        assertEquals("Убежище", again.place(place.id)!!.title)
        again.savePlace(again.place(place.id)!!.copy(title = "Новое"), emptyList(), ids)
        again.settled()
        assertEquals("Новое", run { again.api.places("") }!!.first.single().title)
        assertTrue(again.saved.synced.single().photos.isEmpty())
        again.deletePlace(again.place(place.id)!!)
        again.settled()
        assertTrue(run { again.api.places("") }!!.first.isEmpty())
        assertNotNull(again.user)
        assertFalse(run { again.deleteAccount("wrong") })
        assertTrue(run { again.deleteAccount("password1") })
        assertNull(again.user)
    }
}
