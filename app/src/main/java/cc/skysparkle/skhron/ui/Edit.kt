package cc.skysparkle.skhron.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.Access
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.Hazard
import cc.skysparkle.skhron.Place
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Screen
import cc.skysparkle.skhron.Visibility
import cc.skysparkle.skhron.parsePoint
import cc.skysparkle.skhron.point
import cc.skysparkle.skhron.text
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

private const val MAX_PHOTOS = 12
private val DANGER = listOf(R.string.danger_1, R.string.danger_2, R.string.danger_3, R.string.danger_4, R.string.danger_5)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(m: AppModel, original: Place, isNew: Boolean) {
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf(original) }
    var coords by remember { mutableStateOf(original.point.text()) }
    var added by remember { mutableStateOf(emptyList<String>()) }
    var removed by remember { mutableStateOf(emptyList<String>()) }
    var importing by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val point = parsePoint(coords)
    val canPhoto = m.isMine(original)

    fun leave() { added.forEach(m.photos::delete); m.back() }
    fun close() { if (p != original || coords != original.point.text() || added.isNotEmpty() || removed.isNotEmpty()) discard = true else leave() }
    BackHandler { close() }

    val free = MAX_PHOTOS - (original.photos.size - removed.size) - added.size
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) { importing = true; scope.launch { added = added + m.importPhotos(uris.take(free)); importing = false } }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar(stringResource(if (isNew) R.string.new_place else R.string.edit), ::close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp, 10.dp), Arrangement.spacedBy(24.dp)) {
            Field(p.title, { p = p.copy(title = it.take(120)) }, label = stringResource(R.string.title))
            Field(coords, { coords = it }, label = stringResource(R.string.coords), error = point == null, note = if (point == null) stringResource(R.string.coords_bad) else null)
            Section(R.string.type) { TypeGrid(setOf(p.type)) { p = p.copy(type = it.key) } }
            Section(R.string.access) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Access.entries.forEach { a -> Chip(stringResource(a.label), p.access == a.key) { p = p.copy(access = a.key) } }
                }
            }
            Section(R.string.danger, stringResource(DANGER[p.danger.coerceIn(1, 5) - 1])) { DangerPicker(p.danger) { p = p.copy(danger = it) } }
            Section(R.string.hazards) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hazard.entries.forEach { h -> Chip(stringResource(h.label), h.key in p.hazards, icon = h.icon) { p = p.copy(hazards = if (h.key in p.hazards) p.hazards - h.key else p.hazards + h.key) } }
                }
            }
            Field(p.description, { p = p.copy(description = it.take(5000)) }, label = stringResource(R.string.description), hint = stringResource(R.string.desc_hint), singleLine = false, minLines = 4)
            if (canPhoto) Section(R.string.photos, stringResource(R.string.photos_hint)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                    val shape = RoundedCornerShape(14.dp)
                    if (free > 0) Box(
                        Modifier.size(96.dp).clip(shape).border(1.dp, c.line, shape).clickable(!importing, stringResource(R.string.cd_add_photo), Role.Button) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, Alignment.Center,
                    ) { if (importing) CircularProgressIndicator(Modifier.size(22.dp), c.text, 2.dp) else Ico(R.drawable.ic_camera, 24.dp) }
                    (added + original.photos.filter { it !in removed }).forEach { ph ->
                        Box(Modifier.size(96.dp).clip(shape).background(c.soft)) {
                            AsyncImage(photoModel(m, ph), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(
                                Modifier.align(Alignment.TopEnd).size(40.dp).clickable(onClickLabel = stringResource(R.string.delete)) {
                                    if (ph in added) { added = added - ph; m.photos.delete(ph) } else removed = removed + ph
                                }, Alignment.Center,
                            ) { Box(Modifier.size(26.dp).background(c.bg, RoundedCornerShape(8.dp)), Alignment.Center) { Ico(R.drawable.ic_close, 15.dp) } }
                        }
                    }
                }
            }
            if (m.isMine(original)) Section(R.string.visibility) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Visibility.entries.forEach { v -> Chip(stringResource(v.label), p.visibility == v.key) { p = p.copy(visibility = v.key) } }
                }
            }
            Row(Modifier.fillMaxWidth().background(c.soft, RoundedCornerShape(14.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Ico(R.drawable.ic_warning, 22.dp, c.warn)
                Text(stringResource(R.string.rule_text), color = c.text, style = T.small)
            }
        }
        Line()
        Btn(stringResource(R.string.save), Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 12.dp), enabled = p.title.isNotBlank() && point != null && !importing) {
            // The text is rounded, so keep the original point unless edited.
            val at = if (coords == original.point.text()) original.point else point!!
            m.savePlace(p.copy(title = p.title.trim(), description = p.description.trim(), lat = at.lat, lon = at.lon), added, removed)
            if (isNew) m.replace(Screen.Detail(p.id)) else m.back()
        }
    }
    if (discard) Confirm(stringResource(R.string.discard_q), null, stringResource(R.string.discard), { discard = false }) { leave() }
}

@Composable
private fun Section(label: Int, note: String? = null, content: @Composable () -> Unit) = Column {
    Label(stringResource(label), Modifier.padding(bottom = 10.dp))
    content()
    if (note != null) Text(note, Modifier.padding(top = 9.dp), c.sub, style = T.small)
}
