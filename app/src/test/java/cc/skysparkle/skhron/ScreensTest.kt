package cc.skysparkle.skhron

import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Location
import android.location.LocationManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cc.skysparkle.skhron.ui.AccountScreen
import cc.skysparkle.skhron.ui.DetailScreen
import cc.skysparkle.skhron.ui.EditScreen
import cc.skysparkle.skhron.ui.HomeScreen
import cc.skysparkle.skhron.ui.ListScreen
import cc.skysparkle.skhron.ui.LoginScreen
import cc.skysparkle.skhron.ui.MapScreen
import cc.skysparkle.skhron.ui.MapState
import cc.skysparkle.skhron.ui.SkhronTheme
import cc.skysparkle.skhron.ui.c
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

class TestApp : App() {
    override fun startMaps() = Unit
}

/** Every screen opens in every language. Screenshots go to app/build/screens. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ScreensTest(private val lang: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun model(filled: Boolean): AppModel {
        val app = RuntimeEnvironment.getApplication() as App
        val me = User("u1", "Medved", admin = true)
        val types = listOf(PlaceType.Bunker, PlaceType.Drain, PlaceType.Factory, PlaceType.Manor, PlaceType.Mine, PlaceType.Military)
        val places = types.mapIndexed { i, t ->
            Place("p$i", t.key, app.getString(t.label) + " №${i + 7}", "54° · 2 × 30 m", 54.68 + i * .01, 25.28, Access.entries[i % 5].key, i % 5 + 1,
                listOf("water", "gas", "collapse"), ownerId = if (i % 2 == 0) "u1" else "u2", ownerName = "Medved", updatedAt = System.currentTimeMillis() - 7200_000, favorite = i == 1)
        }
        val s = if (filled) Saved(user = me, synced = places, drafts = mapOf("p2" to places[2])) else Saved()
        File(app.filesDir, "state.json").writeText(AppJson.encodeToString(Saved.serializer(), s))
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setLastKnownLocation(LocationManager.GPS_PROVIDER, Location("gps").apply { latitude = 54.687; longitude = 25.28 })
        return AppModel(app).also { it.startLocation() }
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        val dir = File("build/screens").apply { mkdirs() }
        rule.setContent { CompositionLocalProvider(LocalInspectionMode provides true) { SkhronTheme(if (dark) ThemeMode.Dark else ThemeMode.Light) { Box(Modifier.fillMaxSize().background(c.bg)) { content() } } } }
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(dir, "$name-$lang.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val size = "w400dp-h860dp-xhdpi"
    private fun setup() = RuntimeEnvironment.setQualifiers("$lang-$size")

    @Test fun home() { setup(); val m = model(true); shot("home") { HomeScreen(m) } }
    @Test fun list() { setup(); val m = model(true); shot("list", dark = true) { ListScreen(m, false) } }
    @Test fun favorites() { setup(); val m = model(false); shot("empty") { ListScreen(m, true) } }
    @Test fun nothing() { setup(); val m = model(false); shot("search", dark = true) { ListScreen(m, false) } }
    @Test fun map() { setup(); val m = model(true); shot("map") { MapScreen(m, MapState(null, 9.0), Screen.Map(pick = false)) } }
    @Test fun pick() { setup(); val m = model(true); shot("pick", dark = true) { MapScreen(m, MapState(null, 9.0), Screen.Map(pick = true)) } }
    @Test fun detail() { setup(); val m = model(true); shot("detail", dark = true) { DetailScreen(m, "p1") } }
    @Test fun edit() { setup(); val m = model(true); shot("edit") { EditScreen(m, m.place("p0")!!, false) } }
    @Test fun login() { setup(); val m = model(false); shot("login") { LoginScreen(m) } }
    @Test fun account() { setup(); val m = model(true); shot("account", dark = true) { AccountScreen(m) } }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun langs() = listOf("en", "ru", "lt", "de", "es", "zh", "ja").map { arrayOf(it) }
    }
}
