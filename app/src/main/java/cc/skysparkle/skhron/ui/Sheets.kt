package cc.skysparkle.skhron.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.Access
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.Filter
import cc.skysparkle.skhron.Layer
import cc.skysparkle.skhron.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.bg, contentWindowInsets = { WindowInsets(0) },
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), tonalElevation = 0.dp,
    dragHandle = { Box(Modifier.padding(vertical = 12.dp).size(44.dp, 5.dp).background(c.line, CircleShape)) },
) { Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * .86f).dp), content = content) }

private val RADII = listOf(1, 2, 5, 10, 20, 30, 50, 100)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(m: AppModel, onClose: () -> Unit) = Sheet(onClose) {
    val f = m.filter
    val count = remember(f, m.places, m.me) { f.apply(m.places, m.me, m.user?.id).size }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Text(stringResource(R.string.filters), color = c.text, style = T.h2)
        Label(stringResource(R.string.filter_radius), Modifier.padding(top = 22.dp))
        Text(f.radiusKm?.let { stringResource(R.string.km, "$it") } ?: stringResource(R.string.filter_any), Modifier.padding(top = 4.dp), c.text, style = T.hero)
        val index = f.radiusKm?.let(RADII::indexOf) ?: RADII.size
        Slider(
            index.toFloat(), { m.filter = f.copy(radiusKm = RADII.getOrNull(Math.round(it))) }, valueRange = 0f..RADII.size.toFloat(), steps = RADII.size - 1,
            colors = SliderDefaults.colors(activeTickColor = c.accent, inactiveTickColor = c.line),
            thumb = { Box(Modifier.size(22.dp).background(c.accent, CircleShape)) },
            track = { SliderDefaults.Track(it, Modifier.height(4.dp), colors = SliderDefaults.colors(inactiveTrackColor = c.line, activeTickColor = c.accent, inactiveTickColor = c.line), drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
        )
        if (m.me == null) Text(stringResource(R.string.filter_no_gps), color = c.sub, style = T.small)

        Label(stringResource(R.string.type), Modifier.padding(top = 22.dp, bottom = 10.dp))
        TypeGrid(f.types) { t -> m.filter = f.copy(types = if (t.key in f.types) f.types - t.key else f.types + t.key) }

        Label(stringResource(R.string.access), Modifier.padding(top = 22.dp, bottom = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Access.entries.forEach { a -> Chip(stringResource(a.label), a.key in f.access) { m.filter = f.copy(access = if (a.key in f.access) f.access - a.key else f.access + a.key) } }
        }
        Label(stringResource(R.string.filter_danger), Modifier.padding(top = 22.dp, bottom = 10.dp))
        DangerPicker(f.maxDanger) { m.filter = f.copy(maxDanger = it) }
    }
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        Btn(stringResource(R.string.reset), primary = false) { m.filter = Filter(query = f.query) }
        Btn(stringResource(R.string.show_n, count), Modifier.weight(1f), onClick = onClose)
    }
}

@Composable
fun DangerPicker(value: Int, onChange: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    (1..5).forEach { n -> Chip("$n", n == value, Modifier.weight(1f)) { onChange(n) } }
}

@Composable
fun LayerSheet(m: AppModel, state: MapState, onClose: () -> Unit) = Sheet(onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(R.string.map), Modifier.padding(start = 24.dp, bottom = 12.dp), c.text, style = T.h2)
        Layer.entries.forEach { l ->
            val on = l == m.saved.layer
            Row(Modifier.fillMaxWidth().clickable { m.setLayer(l) }.heightIn(min = 56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(l.label), Modifier.weight(1f), c.text, style = T.title)
                AnimatedVisibility(on, enter = scaleIn(spring(.45f)) + fadeIn(), exit = scaleOut() + fadeOut()) { Ico(R.drawable.ic_check, 24.dp) }
            }
            Line()
        }
        OfflineSection(m, state)
    }
}

private class Region(val region: OfflineRegion, val name: String, val status: OfflineRegionStatus?)

@Composable
private fun OfflineSection(m: AppModel, state: MapState) = Column(Modifier.padding(24.dp, 20.dp)) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val manager = remember { OfflineManager.getInstance(context) }
    var regions by remember { mutableStateOf<List<Region>>(emptyList()) }
    var progress by remember { mutableStateOf<Int?>(null) }

    fun reload() = manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
        override fun onList(offlineRegions: Array<OfflineRegion>?) {
            regions = emptyList()
            offlineRegions?.forEach { r ->
                r.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                    override fun onStatus(status: OfflineRegionStatus?) {
                        // Resume downloads interrupted by closing the app.
                        if (status?.isComplete == false) r.setDownloadState(OfflineRegion.STATE_ACTIVE)
                        regions = (regions.filter { it.region.id != r.id } + Region(r, r.metadata.decodeToString(), status)).sortedBy { it.region.id }
                    }
                    override fun onError(error: String?) {}
                })
            }
        }
        override fun onError(error: String) {}
    })
    LaunchedEffect(Unit) { reload() }

    fun download() {
        val bounds = state.bounds ?: return
        // OpenFreeMap tiles end at zoom 14, deeper zooms reuse them.
        val def = OfflineTilePyramidRegionDefinition(m.saved.layer.url!!, bounds, 5.0, 14.0, density)
        val name = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date())
        progress = 0
        manager.createOfflineRegion(def, name.encodeToByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                fun stop() { offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE); offlineRegion.setObserver(null); progress = null; reload() }
                offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        if (status.isComplete) { stop(); m.say(R.string.offline_done) }
                        else if (status.requiredResourceCount > 0) progress = (100 * status.completedResourceCount / status.requiredResourceCount).toInt()
                    }
                    // The downloader retries by itself, so only report it.
                    override fun onError(error: OfflineRegionError) { m.say(R.string.offline_failed) }
                    override fun mapboxTileCountLimitExceeded(limit: Long) { stop(); m.say(R.string.offline_failed) }
                })
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }
            override fun onError(error: String) { progress = null; m.say(R.string.offline_failed) }
        })
    }

    Text(stringResource(R.string.offline_title), color = c.text, style = T.title)
    Text(
        stringResource(if (m.saved.layer.url == null) R.string.offline_topo else if (state.zoom < 9) R.string.offline_zoom else R.string.offline_hint),
        Modifier.padding(top = 2.dp, bottom = 14.dp), c.sub, style = T.small,
    )
    Btn(
        progress?.let { "$it %" } ?: stringResource(R.string.offline_download), Modifier.fillMaxWidth(),
        R.drawable.ic_download, enabled = progress == null && m.saved.layer.url != null && state.zoom >= 9 && state.bounds != null,
    ) { download() }

    regions.forEach { r ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(r.name, Modifier.weight(1f), c.text, style = T.body)
            val size = stringResource(R.string.offline_size, "%.1f".format(Locale.getDefault(), (r.status?.completedResourceSize ?: 0) / 1048576.0))
            if (r.status?.isComplete == false) Box(Modifier.padding(end = 8.dp).spinWhile(true)) { Ico(R.drawable.ic_sync, 16.dp, c.sub) }
            Text(size, color = c.sub, style = T.small)
            IconBtn(R.drawable.ic_trash, stringResource(R.string.delete)) {
                r.region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                    override fun onDelete() { reload() }
                    override fun onError(error: String) {}
                })
            }
        }
    }
}
