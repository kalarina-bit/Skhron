package cc.skysparkle.skhron

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data class Map(val focus: Point? = null, val pick: Boolean = false) : Screen
    data class Places(val favorites: Boolean = false) : Screen
    data class Detail(val id: String) : Screen
    data class Edit(val place: Place, val isNew: Boolean) : Screen
    data object Login : Screen
    data object Account : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    val photos = Photos(app)
    val api = (app as App).api

    var saved by mutableStateOf(store.load().let { if (it.server.isEmpty()) it.copy(server = normalizeServer(BuildConfig.SERVER) ?: "") else it })
        private set
    val places by derivedStateOf { saved.places() }
    val user get() = saved.user

    val stack = mutableStateListOf<Screen>(Screen.Home)
    var filter by mutableStateOf(Filter())
    var me by mutableStateOf<Point?>(null)
        private set
    var syncing by mutableStateOf(false)
        private set
    /** null: not tried yet, false: the server didn't answer. */
    var online by mutableStateOf<Boolean?>(null)
        private set

    private val messageQueue = Channel<String>(Channel.BUFFERED)
    val messages = messageQueue.receiveAsFlow()

    private val toSave = MutableStateFlow(saved)

    private val network by lazy {
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) { viewModelScope.launch { if (online == false || saved.pendingCount > 0) sync() } }
        }
    }

    override fun onCleared() {
        getApplication<Application>().getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
        stopLocation()
    }

    private fun update(change: (Saved) -> Saved) {
        saved = change(saved)
        toSave.value = saved
    }

    fun say(@StringRes id: Int, vararg args: Any) { messageQueue.trySend(getApplication<Application>().getString(id, *args)) }
    private fun say(e: Exception) { say(if (e is ApiException) errorText(e.error) else R.string.err_offline) }

    // ---------- Navigation ----------

    fun open(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }

    // ---------- Location ----------

    private val locations = app.getSystemService(LocationManager::class.java)
    private var best: Location? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            // A coarse network fix must not replace a fresh GPS one.
            val b = best
            if (b != null && l.accuracy > b.accuracy * 2 && l.elapsedRealtimeNanos - b.elapsedRealtimeNanos < 60_000_000_000) return
            best = l
            me = Point(l.latitude, l.longitude)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("needed on Android 9 and older") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
    }

    fun hasLocationPermission(c: Context = getApplication()) =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    fun startLocation() {
        if (!hasLocationPermission()) return
        locations.removeUpdates(listener)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (p !in locations.allProviders) continue
            // GPS throws without the fine location permission.
            runCatching {
                locations.getLastKnownLocation(p)?.let(listener::onLocationChanged)
                locations.requestLocationUpdates(p, 5000L, 5f, listener, Looper.getMainLooper())
            }
        }
    }
    fun stopLocation() = locations.removeUpdates(listener)
    fun distance(p: Place): Double? = me?.let { distanceKm(it, p.point) }

    // ---------- Places ----------

    fun place(id: String) = places.find { it.id == id }
    fun canEdit(p: Place) = p.ownerId.isEmpty() || p.ownerId == user?.id || user?.admin == true
    fun isMine(p: Place) = p.ownerId.isEmpty() || p.ownerId == user?.id
    fun isPending(id: String) = id in saved.drafts || saved.photoUploads.any { it.placeId == id }
    fun newPlace(at: Point) = Place(UUID.randomUUID().toString(), lat = at.lat, lon = at.lon)

    fun savePlace(p: Place, newPhotos: List<String>, removedPhotos: List<String>) {
        val now = System.currentTimeMillis()
        update { s ->
            val old = s.places().find { it.id == p.id }
            val draft = p.copy(
                ownerId = old?.ownerId ?: s.user?.id.orEmpty(), ownerName = old?.ownerName ?: s.user?.name.orEmpty(),
                createdAt = old?.createdAt ?: now, updatedAt = now,
            )
            val waiting = s.photoUploads.map { it.id }.toSet()
            s.copy(
                drafts = s.drafts + (p.id to draft),
                photoUploads = s.photoUploads.filter { it.id !in removedPhotos } + newPhotos.map { PhotoUpload(it, p.id) },
                photoDeletes = s.photoDeletes + removedPhotos.filter { it !in waiting },
            )
        }
        removedPhotos.forEach(photos::delete)
        sync()
    }

    fun deletePlace(p: Place) {
        update { it.without(p.id).copy(deleted = it.deleted + p.id) }
        p.photos.forEach(photos::delete)
        sync()
    }

    private fun Saved.without(id: String) = copy(
        drafts = drafts - id, favorites = favorites - id,
        photoUploads = photoUploads.filter { it.placeId != id }, commentUploads = commentUploads.filter { it.placeId != id },
    )

    fun toggleFavorite(p: Place) {
        update { it.copy(favorites = it.favorites + (p.id to !p.favorite)) }
        sync()
    }

    fun addComment(placeId: String, text: String) {
        update { it.copy(commentUploads = it.commentUploads + CommentUpload(UUID.randomUUID().toString(), placeId, text.trim(), System.currentTimeMillis())) }
        sync()
    }

    /** Copies photos into app storage and returns their ids. */
    suspend fun importPhotos(uris: List<Uri>): List<String> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            val id = UUID.randomUUID().toString()
            try { photos.import(uri, id); id } catch (_: Exception) { say(R.string.err_photo); null }
        }
    }

    // ---------- Sync ----------

    private var syncJob: Job? = null
    private var again = false

    fun sync() {
        if (saved.server.isEmpty()) return
        if (syncJob?.isActive == true) { again = true; return }
        syncJob = viewModelScope.launch {
            syncing = true
            try {
                do { again = false; syncOnce() } while (again)
                online = true
            } catch (e: ApiException) {
                online = true
                val signedIn = saved.token.isNotEmpty()
                if (e.code == 401 && signedIn) endSession()
                if (e.code != 401 || signedIn) say(e)
            } catch (_: IOException) {
                online = false
            } finally {
                syncing = false
            }
        }
    }

    /** One rejected item must not stop the rest; losing the network or session must. */
    private suspend fun step(send: suspend () -> Unit, done: (Saved) -> Saved, rejected: (Saved) -> Saved = done) {
        try {
            send()
            update(done)
        } catch (e: ApiException) {
            if (e.code == 401) throw e
            say(e)
            update(rejected)
        }
    }

    private suspend fun syncOnce() {
        val server = saved.server
        if (saved.token.isNotEmpty()) {
            for (id in saved.deleted)
                step({ api.deletePlace(id) }, { s -> s.copy(deleted = s.deleted - id, synced = s.synced.filter { it.id != id }) }, { it.copy(deleted = it.deleted - id) })

            for ((id, sent) in saved.drafts) {
                var gone = false
                step(
                    { try { api.putPlace(sent) } catch (e: ApiException) { gone = e.code == 410; throw e } },
                    { s ->
                        // Edited while being sent: keep the draft for the next round.
                        val unchanged = s.drafts[id] === sent
                        if (!unchanged && id in s.drafts) again = true
                        val old = s.synced.find { it.id == id }
                        val stored = sent.copy(
                            ownerId = sent.ownerId.ifEmpty { s.user?.id.orEmpty() }, ownerName = sent.ownerName.ifEmpty { s.user?.name.orEmpty() },
                            photos = old?.photos.orEmpty(), comments = old?.comments ?: 0, favorite = old?.favorite ?: false,
                        )
                        s.copy(drafts = if (unchanged) s.drafts - id else s.drafts, synced = s.synced.filter { it.id != id } + stored)
                    },
                    // Drop places deleted on the server, keep other rejected drafts so they can be fixed.
                    { s -> if (gone) s.without(id).copy(synced = s.synced.filter { it.id != id }) else s },
                )
            }

            for (ph in saved.photoUploads.filter { it.placeId !in saved.drafts }) {
                val file = photos.file(ph.id)
                val drop = { s: Saved -> s.copy(photoUploads = s.photoUploads - ph) }
                if (!file.exists()) { update(drop); continue }
                step({ api.putPhoto(ph, file) }, { s ->
                    drop(s).copy(synced = s.synced.map { if (it.id == ph.placeId) it.copy(photos = it.photos + ph.id) else it })
                }, drop)
            }
            for (id in saved.photoDeletes)
                step({ api.deletePhoto(id) }, { s -> s.copy(photoDeletes = s.photoDeletes - id, synced = s.synced.map { it.copy(photos = it.photos - id) }) }, { it.copy(photoDeletes = it.photoDeletes - id) })

            for ((id, on) in saved.favorites.filterKeys { it !in saved.drafts })
                step({ api.setFavorite(id, on) }, { s ->
                    s.copy(favorites = if (s.favorites[id] == on) s.favorites - id else s.favorites, synced = s.synced.map { if (it.id == id) it.copy(favorite = on) else it })
                }, { it.copy(favorites = it.favorites - id) })

            for (c in saved.commentUploads.filter { it.placeId !in saved.drafts })
                step({ api.putComment(c) }, { s ->
                    s.copy(commentUploads = s.commentUploads - c, synced = s.synced.map { if (it.id == c.placeId) it.copy(comments = it.comments + 1) else it })
                }, { it.copy(commentUploads = it.commentUploads - c) })
        } else {
            val info = api.info(server)
            update { it.copy(info = info) }
            if (!info.guestRead) return
        }
        val token = saved.token
        val fresh = api.places(saved.etag)
        if (server == saved.server && token == saved.token) update {
            it.copy(synced = fresh?.first ?: it.synced, etag = fresh?.second ?: it.etag, syncedAt = System.currentTimeMillis())
        }
    }

    // ---------- Account ----------

    /** Shows the error and returns null on failure. */
    suspend fun <T> ask(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        say(e)
        null
    }

    suspend fun connect(address: String): Boolean {
        val server = normalizeServer(address)
        if (server == null) { say(R.string.err_address); return false }
        val info = try { api.info(server) } catch (e: CancellationException) { throw e } catch (_: Exception) { say(R.string.err_connect); return false }
        if (server != saved.server) endSession()
        update { it.copy(server = server, info = info) }
        api.configure(server, saved.token)
        sync()
        return true
    }

    fun signedIn(s: Session) {
        update { it.copy(token = s.token, user = s.user) }
        api.configure(saved.server, s.token)
        sync()
    }

    /** Forgets everything from the server; unsent places stay on the phone. */
    private fun endSession() {
        update { s ->
            s.copy(
                token = "", user = null, synced = emptyList(), etag = "", syncedAt = 0, favorites = emptyMap(), photoDeletes = emptySet(), deleted = emptySet(),
                commentUploads = emptyList(), photoUploads = s.photoUploads.filter { it.placeId in s.drafts },
            )
        }
        api.configure(saved.server, "")
        SingletonImageLoader.get(getApplication()).run { memoryCache?.clear(); diskCache?.clear() }
    }

    fun logout() {
        viewModelScope.launch {
            syncJob?.cancel()
            try { api.logout() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            endSession()
        }
    }

    suspend fun deleteAccount(password: String): Boolean = ask { api.deleteAccount(password); syncJob?.cancel(); endSession(); true } == true

    fun setLayer(l: Layer) = update { it.copy(layer = l) }
    fun setTheme(t: ThemeMode) = update { it.copy(theme = t) }

    // Last, so that all fields above are initialised.
    init {
        api.configure(saved.server, saved.token)
        viewModelScope.launch(Dispatchers.IO) {
            toSave.collectLatest { s -> runCatching { store.save(s) }.onFailure { say(R.string.err_storage) } }
        }
        // Back above ground and online: send what has piled up.
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.registerDefaultNetworkCallback(network)
        sync()
    }
}
