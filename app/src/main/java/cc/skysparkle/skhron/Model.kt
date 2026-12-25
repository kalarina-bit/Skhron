package cc.skysparkle.skhron

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Keys match the lists in server/src/index.ts.

enum class PlaceType(val key: String, @StringRes val label: Int, @DrawableRes val icon: Int, val color: Long) {
    Bunker("bunker", R.string.type_bunker, R.drawable.ic_type_bunker, 0xFF6D28D9),
    Tunnel("tunnel", R.string.type_tunnel, R.drawable.ic_type_tunnel, 0xFF1D4ED8),
    Drain("drain", R.string.type_drain, R.drawable.ic_type_drain, 0xFF0E7490),
    Factory("factory", R.string.type_factory, R.drawable.ic_type_factory, 0xFFB45309),
    Building("building", R.string.type_building, R.drawable.ic_type_building, 0xFF78716C),
    Military("military", R.string.type_military, R.drawable.ic_type_military, 0xFF4D7C0F),
    Medical("medical", R.string.type_medical, R.drawable.ic_type_medical, 0xFFDB2777),
    Mine("mine", R.string.type_mine, R.drawable.ic_type_mine, 0xFF854D0E),
    Manor("manor", R.string.type_manor, R.drawable.ic_type_manor, 0xFFA21CAF),
    Roof("roof", R.string.type_roof, R.drawable.ic_type_roof, 0xFF0284C7),
    Rail("rail", R.string.type_rail, R.drawable.ic_type_rail, 0xFF475569),
    Entrance("entrance", R.string.type_entrance, R.drawable.ic_type_entrance, 0xFF0D9488),
    Camp("camp", R.string.type_camp, R.drawable.ic_type_camp, 0xFF15803D),
    Danger("danger", R.string.type_danger, R.drawable.ic_type_danger, 0xFFDC2626),
    Other("other", R.string.type_other, R.drawable.ic_type_other, 0xFF9CA3AF);

    val tint get() = Color(color)

    companion object { fun of(key: String) = entries.find { it.key == key } ?: Other }
}

enum class Access(val key: String, @StringRes val label: Int) {
    Open("open", R.string.access_open),
    Hard("hard", R.string.access_hard),
    Guarded("guarded", R.string.access_guarded),
    Closed("closed", R.string.access_closed),
    Gone("gone", R.string.access_gone);

    companion object { fun of(key: String) = entries.find { it.key == key } ?: Open }
}

enum class Hazard(val key: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    Gas("gas", R.string.hazard_gas, R.drawable.ic_hazard_gas),
    Water("water", R.string.hazard_water, R.drawable.ic_hazard_water),
    Collapse("collapse", R.string.hazard_collapse, R.drawable.ic_hazard_collapse),
    Height("height", R.string.hazard_height, R.drawable.ic_hazard_height),
    Radiation("radiation", R.string.hazard_radiation, R.drawable.ic_hazard_radiation),
    Chemical("chemical", R.string.hazard_chemical, R.drawable.ic_hazard_chemical),
    Electric("electric", R.string.hazard_electric, R.drawable.ic_hazard_electric),
    Dogs("dogs", R.string.hazard_dogs, R.drawable.ic_hazard_dogs),
    People("people", R.string.hazard_people, R.drawable.ic_hazard_people);

    companion object { fun of(key: String) = entries.find { it.key == key } }
}

enum class Visibility(val key: String, @StringRes val label: Int) {
    Private("private", R.string.vis_private),
    Members("members", R.string.vis_members),
    Public("public", R.string.vis_public);

    companion object { fun of(key: String) = entries.find { it.key == key } ?: Members }
}

enum class Layer(val key: String, @StringRes val label: Int, val url: String?, val dark: Boolean = false) {
    Light("positron", R.string.layer_light, "https://tiles.openfreemap.org/styles/positron"),
    Night("dark", R.string.layer_dark, "https://tiles.openfreemap.org/styles/dark", dark = true),
    Detailed("liberty", R.string.layer_detailed, "https://tiles.openfreemap.org/styles/liberty"),
    // OpenTopoMap forbids bulk downloads, so this layer has no offline mode.
    Topo("topo", R.string.layer_topo, null);
}

@Serializable
data class Place(
    val id: String,
    val type: String = PlaceType.Building.key,
    val title: String = "",
    val description: String = "",
    val lat: Double,
    val lon: Double,
    val access: String = Access.Open.key,
    val danger: Int = 2,
    val hazards: List<String> = emptyList(),
    val visibility: String = Visibility.Members.key,
    val ownerId: String = "",
    val ownerName: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val photos: List<String> = emptyList(),
    val comments: Int = 0,
    val favorite: Boolean = false,
)

@Serializable data class User(val id: String, val name: String, val admin: Boolean = false)
@Serializable data class Session(val token: String, val user: User)
@Serializable data class ServerInfo(val app: String = "", val name: String = "", val registration: String = "invite", val guestRead: Boolean = false)
@Serializable data class Comment(val id: String, val text: String, val createdAt: Long, val userId: String = "", val userName: String = "")
@Serializable data class Report(val id: String, val reason: String, val createdAt: Long, val placeId: String, val placeTitle: String, val userName: String)

@Serializable data class PhotoUpload(val id: String, val placeId: String)
@Serializable data class CommentUpload(val id: String, val placeId: String, val text: String, val createdAt: Long)

/** Everything kept between launches: a copy of the server's places and the queue of unsent changes. */
@Serializable
data class Saved(
    val server: String = "",
    val info: ServerInfo? = null,
    val token: String = "",
    val user: User? = null,
    val layer: Layer = Layer.Light,
    val theme: ThemeMode = ThemeMode.System,
    val syncedAt: Long = 0,
    /** Version of the server's list; unchanged lists aren't downloaded again. */
    val etag: String = "",
    val synced: List<Place> = emptyList(),
    val drafts: Map<String, Place> = emptyMap(),
    val deleted: Set<String> = emptySet(),
    val favorites: Map<String, Boolean> = emptyMap(),
    val photoUploads: List<PhotoUpload> = emptyList(),
    val photoDeletes: Set<String> = emptySet(),
    val commentUploads: List<CommentUpload> = emptyList(),
) {
    val pendingCount get() = drafts.size + deleted.size + photoUploads.map { it.placeId }.filter { it !in drafts }.distinct().size +
        photoDeletes.size + commentUploads.size

    /** Server places with local changes on top. */
    fun places(): List<Place> {
        val base = synced.associateBy { it.id }
        val uploads = photoUploads.groupBy({ it.placeId }, { it.id })
        val comments = commentUploads.groupingBy { it.placeId }.eachCount()
        return (base.keys + drafts.keys).filter { it !in deleted }.map { id ->
            val server = base[id]
            val p = drafts[id] ?: server!!
            p.copy(
                photos = (server?.photos.orEmpty() + uploads[id].orEmpty()).distinct() - photoDeletes,
                comments = (server?.comments ?: 0) + (comments[id] ?: 0),
                favorite = favorites[id] ?: server?.favorite ?: false,
            )
        }
    }
}

enum class ThemeMode(@StringRes val label: Int) { System(R.string.theme_system), Light(R.string.theme_light), Dark(R.string.theme_dark) }

data class Point(val lat: Double, val lon: Double)

val Place.point get() = Point(lat, lon)

fun distanceKm(a: Point, b: Point): Double {
    val r = Math.PI / 180
    val h = sin((b.lat - a.lat) * r / 2).pow(2) + cos(a.lat * r) * cos(b.lat * r) * sin((b.lon - a.lon) * r / 2).pow(2)
    return 2 * 6371.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Accepts "54.68, 25.28", "54,68 25,28", "N54.68° E25.28°" and negative values. */
fun parsePoint(text: String): Point? {
    val decimalComma = Regex("""\d,\d""").containsMatchIn(text) && !text.contains('.')
    val normal = if (decimalComma) text.replace(Regex("""(?<=\d),(?=\d)"""), ".") else text
    val n = Regex("""-?\d+(?:\.\d+)?""").findAll(normal).map { it.value.toDouble() }.toList()
    if (n.size != 2 || n[0] !in -85.0..85.0 || n[1] !in -180.0..180.0) return null
    return Point(n[0], n[1])
}

fun Point.text() = "%.5f, %.5f".format(java.util.Locale.ROOT, lat, lon)

data class Filter(
    val query: String = "",
    val radiusKm: Int? = null,
    val types: Set<String> = emptySet(),
    val access: Set<String> = emptySet(),
    val maxDanger: Int = 5,
    val mine: Boolean = false,
) {
    val active get() = copy(query = "") != Filter()

    fun apply(places: List<Place>, me: Point?, userId: String?): List<Place> {
        val q = query.trim()
        return places.filter { p ->
            (types.isEmpty() || p.type in types) && (access.isEmpty() || p.access in access) && p.danger <= maxDanger &&
                (!mine || p.ownerId.isEmpty() || p.ownerId == userId) &&
                (radiusKm == null || me == null || distanceKm(me, p.point) <= radiusKm) &&
                (q.isEmpty() || p.title.contains(q, true) || p.description.contains(q, true))
        }.let { list -> if (me != null) list.sortedBy { distanceKm(me, it.point) } else list.sortedByDescending { it.updatedAt } }
    }
}

fun gpx(places: List<Place>): String {
    fun esc(s: String) = s.filter { it >= ' ' || it == '\n' || it == '\t' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    return buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Skhron\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (p in places) append("  <wpt lat=\"${p.lat}\" lon=\"${p.lon}\"><name>${esc(p.title)}</name><desc>${esc(p.description)}</desc><type>${p.type}</type></wpt>\n")
        append("</gpx>\n")
    }
}
