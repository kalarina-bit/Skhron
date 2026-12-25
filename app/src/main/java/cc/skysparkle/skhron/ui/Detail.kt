package cc.skysparkle.skhron.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import android.icu.util.ULocale
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.skysparkle.skhron.Access
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.Comment
import cc.skysparkle.skhron.Hazard
import cc.skysparkle.skhron.Place
import cc.skysparkle.skhron.PlaceType
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Screen
import cc.skysparkle.skhron.point
import cc.skysparkle.skhron.text
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

fun Context.shareText(text: String) =
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

@Composable
fun photoModel(m: AppModel, id: String): Any = remember(id) { m.photos.file(id).takeIf { it.exists() } ?: m.api.photoUrl(id) }

@Composable
fun timeAgo(at: Long): String {
    val format = RelativeDateTimeFormatter.getInstance(ULocale.forLocale(LocalConfiguration.current.locales[0]))
    val minutes = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> format.format(Direction.PLAIN, AbsoluteUnit.NOW)
        minutes < 60 -> format.format(minutes.toDouble(), Direction.LAST, RelativeUnit.MINUTES)
        minutes < 1440 -> format.format((minutes / 60).toDouble(), Direction.LAST, RelativeUnit.HOURS)
        minutes < 43200 -> format.format((minutes / 1440).toDouble(), Direction.LAST, RelativeUnit.DAYS)
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM, LocalConfiguration.current.locales[0]).format(Date(at))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(m: AppModel, id: String) {
    val p = m.place(id)
    if (p == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar("", m::back)
            Text(stringResource(R.string.err_gone), Modifier.padding(24.dp), c.sub, style = T.body)
        }
        return
    }
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var complain by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Int?>(null) }
    val type = PlaceType.of(p.type)
    val access = Access.of(p.access)

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar("", m::back) {
            if (m.canEdit(p)) IconBtn(R.drawable.ic_edit, stringResource(R.string.edit)) { m.open(Screen.Edit(p, false)) }
            IconBtn(R.drawable.ic_share, stringResource(R.string.share)) {
                context.shareText("${p.title}\n${p.point.text()}\nhttps://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=16/${p.lat}/${p.lon}")
            }
            FavBtn(p.favorite) { m.toggleFavorite(p) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(180.dp)) {
                val state = remember(p.lat, p.lon) { MapState(p.point, 14.0) }
                MapBox(state, m.saved.layer, remember(p) { listOf(p.copy(title = "")) }, m.me, Modifier.fillMaxSize(), interactive = false)
                // Opens the full map; the bottom edge stays free for the attribution.
                Box(Modifier.fillMaxSize().padding(bottom = 36.dp).clickable { m.open(Screen.Map(focus = p.point)) })
            }
            Column(Modifier.padding(horizontal = 24.dp).appear(0)) {
                Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    TypeBadge(type)
                    if (m.isPending(id)) Label(stringResource(R.string.pending), color = c.warn)
                }
                Text(p.title, Modifier.padding(top = 12.dp), c.text, style = T.h1)
                val copied = stringResource(R.string.copied)
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(p.title, p.point.text()))
                    // Android 13+ shows its own confirmation.
                    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
                }.padding(vertical = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                    Ico(R.drawable.ic_pin, 15.dp, c.sub)
                    Text(p.point.text(), color = c.sub, style = T.body)
                    Ico(R.drawable.ic_copy, 14.dp, c.sub)
                }
            }
            Line(Modifier.padding(top = 8.dp))
            Row(Modifier.height(IntrinsicSize.Min)) {
                Cell(stringResource(R.string.danger), "${p.danger}/5", Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
                Cell(stringResource(R.string.distance), m.distance(p)?.let { kmText(it) } ?: "—", Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
                Cell(stringResource(R.string.reports), "${p.comments}", Modifier.weight(1f))
            }
            Line()
            Column(Modifier.padding(24.dp, 18.dp).appear(1)) {
                Label(stringResource(R.string.access))
                Text(stringResource(access.label), color = c.text, style = T.hero)
                if (p.hazards.isNotEmpty()) {
                    Label(stringResource(R.string.hazards), Modifier.padding(top = 20.dp, bottom = 9.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        p.hazards.mapNotNull(Hazard::of).forEach { h ->
                            Row(Modifier.background(c.soft, RoundedCornerShape(8.dp)).padding(10.dp, 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                                Ico(h.icon, 18.dp, c.warn)
                                Text(stringResource(h.label), color = c.text, style = T.small)
                            }
                        }
                    }
                }
                Btn(stringResource(R.string.route), Modifier.fillMaxWidth().padding(top = 22.dp), R.drawable.ic_route) {
                    val uri = Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(${Uri.encode(p.title)})")
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: ActivityNotFoundException) { m.say(R.string.no_map_app) }
                }
                Btn(stringResource(R.string.warn), Modifier.fillMaxWidth().padding(top = 10.dp), R.drawable.ic_siren, primary = false) { warn = true }
            }
            if (p.photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(24.dp, 6.dp), Arrangement.spacedBy(10.dp)) {
                p.photos.forEachIndexed { i, ph ->
                    AsyncImage(photoModel(m, ph), stringResource(R.string.photos), Modifier.size(150.dp, 190.dp).clip(RoundedCornerShape(16.dp)).background(c.soft).clickable { photo = i }, contentScale = ContentScale.Crop)
                }
            }
            Column(Modifier.padding(24.dp, 16.dp)) {
                if (p.description.isNotEmpty()) {
                    Label(stringResource(R.string.description), Modifier.padding(bottom = 7.dp))
                    Text(p.description, color = c.text, style = T.body)
                }
                Text(listOf(p.ownerName, timeAgo(p.updatedAt)).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 12.dp), c.sub, style = T.small)
            }
            Line()
            Reports(m, p)
            Line()
            Row(Modifier.padding(24.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
                if (m.canEdit(p)) Btn(stringResource(R.string.delete), Modifier.weight(1f), R.drawable.ic_trash, primary = false) { confirmDelete = true }
                if (m.user != null && !m.isMine(p)) Btn(stringResource(R.string.complain), Modifier.weight(1f), R.drawable.ic_flag, primary = false) { complain = true }
            }
        }
    }

    if (confirmDelete) Confirm(stringResource(R.string.delete_place_q), stringResource(R.string.delete_place_text), stringResource(R.string.delete), { confirmDelete = false }) { m.back(); m.deletePlace(p) }
    if (complain) ComplainSheet(m, p) { complain = false }
    if (warn) WarnSheet(p) { warn = false }
    photo?.let { start -> PhotoViewer(m, p.photos, start) { photo = null } }
}

@Composable
private fun Cell(label: String, value: String, modifier: Modifier) = Column(modifier.padding(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 8.dp)) {
    Label(label)
    Text(value, Modifier.padding(top = 5.dp), c.text, style = T.title)
}

@Composable
private fun Reports(m: AppModel, p: Place) = Column(Modifier.animateContentSize().padding(24.dp, 18.dp)) {
    var loaded by remember { mutableStateOf<List<Comment>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Comment?>(null) }
    val scope = rememberCoroutineScope()
    val waiting = m.saved.commentUploads.filter { it.placeId == p.id }
    val onServer = m.saved.synced.any { it.id == p.id }

    // Reload when a report is sent or received.
    LaunchedEffect(p.id, onServer, p.comments, waiting.size, m.syncing) {
        if (!onServer || m.syncing) return@LaunchedEffect
        try { loaded = m.api.comments(p.id); failed = false } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    val own = waiting.map { Comment(it.id, it.text, it.createdAt, userName = m.user?.name.orEmpty()) }
    val all = own.reversed() + loaded.orEmpty().filter { l -> own.none { it.id == l.id } }

    Label(stringResource(R.string.reports), Modifier.padding(bottom = 12.dp))
    if (m.user != null) Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        Field(text, { text = it.take(2000) }, Modifier.weight(1f), hint = stringResource(R.string.report_hint), singleLine = false)
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(if (text.isBlank()) c.line else c.accent)
                .clickable(text.isNotBlank(), stringResource(R.string.send), Role.Button) { m.addComment(p.id, text); text = "" },
            Alignment.Center,
        ) { Ico(R.drawable.ic_send, tint = if (text.isBlank()) c.sub else c.onAccent) }
    }
    if (all.isEmpty()) Text(stringResource(if (failed) R.string.status_offline else R.string.reports_empty), Modifier.padding(vertical = 8.dp), c.sub, style = T.body)
    all.forEach { r ->
        Row(Modifier.padding(top = 10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(r.userName, color = c.text, style = T.title)
                Text(r.text, Modifier.padding(vertical = 3.dp), c.text, style = T.body)
                Label(if (own.any { it.id == r.id }) stringResource(R.string.pending) else timeAgo(r.createdAt).uppercase())
            }
            if (r.userId.isNotEmpty() && (r.userId == m.user?.id || m.user?.admin == true)) IconBtn(R.drawable.ic_trash, stringResource(R.string.delete), tint = c.sub) { deleting = r }
        }
    }
    deleting?.let { r ->
        Confirm(stringResource(R.string.delete_report_q), null, stringResource(R.string.delete), { deleting = null }) {
            scope.launch { m.ask { m.api.deleteComment(r.id); loaded = loaded?.filter { it.id != r.id }; m.sync() } }
        }
    }
}

@Composable
private fun ComplainSheet(m: AppModel, p: Place, onClose: () -> Unit) = Sheet(onClose) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.navigationBarsPadding().imePadding().padding(24.dp, 4.dp, 24.dp, 20.dp)) {
        Text(stringResource(R.string.complain), Modifier.padding(bottom = 14.dp), c.text, style = T.h2)
        Field(text, { text = it.take(500) }, hint = stringResource(R.string.complain_hint), singleLine = false, minLines = 3)
        Btn(stringResource(R.string.send), Modifier.fillMaxWidth().padding(top = 14.dp), enabled = text.isNotBlank(), busy = busy) {
            busy = true
            scope.launch {
                if (m.ask { m.api.report(p.id, text.trim()) } != null) { m.say(R.string.complain_sent); onClose() }
                busy = false
            }
        }
    }
}

@Composable
private fun WarnSheet(p: Place, onClose: () -> Unit) = Sheet(onClose) {
    val context = LocalContext.current
    val resources = LocalResources.current
    Column(Modifier.navigationBarsPadding().padding(24.dp, 4.dp, 24.dp, 20.dp)) {
        Text(stringResource(R.string.warn_title), Modifier.padding(bottom = 16.dp), color = c.text, style = T.h2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(listOf(1, 2, 3), listOf(4, 6, 12)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { h ->
                        Btn(stringResource(R.string.warn_hours, h), Modifier.weight(1f), primary = false) {
                            val until = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(System.currentTimeMillis() + h * 3600_000L))
                            val link = "https://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=16/${p.lat}/${p.lon}"
                            context.shareText(resources.getString(R.string.warn_message, p.title, p.point.text(), link, until))
                            onClose()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoViewer(m: AppModel, ids: List<String>, start: Int, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val pager = rememberPagerState(start) { ids.size }
        var zoom by remember(pager.currentPage) { mutableStateOf(1f) }
        var x by remember(pager.currentPage) { mutableStateOf(0f) }
        var y by remember(pager.currentPage) { mutableStateOf(0f) }
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = zoom == 1f) { i ->
            val here = i == pager.currentPage
            AsyncImage(photoModel(m, ids[i]), stringResource(R.string.photos), Modifier.fillMaxSize().graphicsLayer {
                if (here) { scaleX = zoom; scaleY = zoom; translationX = x; translationY = y }
            }, contentScale = ContentScale.Fit)
        }
        // Pan and pinch work once zoomed in with the buttons; otherwise the pager swipes.
        if (zoom > 1f) Box(Modifier.fillMaxSize().pointerInput(pager.currentPage) {
            detectTransformGestures { _, pan, k, _ ->
                zoom = (zoom * k).coerceIn(1f, 6f)
                val mx = size.width * (zoom - 1) / 2; val my = size.height * (zoom - 1) / 2
                x = (x + pan.x).coerceIn(-mx, mx); y = (y + pan.y).coerceIn(-my, my)
            }
        })
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            IconBtn(R.drawable.ic_minus, stringResource(R.string.cd_zoom_out), tint = Color.White) { zoom = (zoom / 2).coerceAtLeast(1f); if (zoom == 1f) { x = 0f; y = 0f } }
            IconBtn(R.drawable.ic_plus, stringResource(R.string.cd_zoom_in), tint = Color.White) { zoom = (zoom * 2).coerceAtMost(6f) }
        }
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) { IconBtn(R.drawable.ic_close, stringResource(R.string.cd_close), tint = Color.White, onClick = onClose) }
    }
}
