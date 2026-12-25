package cc.skysparkle.skhron.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Screen
import cc.skysparkle.skhron.text
import kotlinx.coroutines.launch
import org.maplibre.android.geometry.LatLng

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(m: AppModel, state: MapState, screen: Screen.Map) {
    val scope = rememberCoroutineScope()
    var pick by rememberSaveable { mutableStateOf(screen.pick) }
    var filters by remember { mutableStateOf(false) }
    var layers by remember { mutableStateOf(false) }
    val shown = remember(m.places, m.filter, m.me) { m.filter.apply(m.places, m.me, m.user?.id) }
    val visible = remember(shown, state.bounds) { state.bounds?.let { b -> shown.filter { LatLng(it.lat, it.lon) in b } } ?: emptyList() }

    fun locate() { m.me?.let { state.go(it) } ?: m.say(R.string.err_location) }
    var wantLocate by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        m.startLocation()
        if (m.hasLocationPermission()) wantLocate = m.me == null
        if (!wantLocate) locate()
    }
    fun locateOrAsk() {
        if (m.hasLocationPermission()) locate()
        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(m.me) { if (wantLocate && m.me != null) { wantLocate = false; locate() } }

    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.map) {
        if (state.map != null && !focused) {
            focused = true
            val me = m.me
            // New places are mostly added where you stand.
            if (screen.focus != null) state.go(screen.focus, 15.0) else if (screen.pick && me != null) state.go(me, 16.0)
        }
    }

    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val peek = if (pick) 0.dp else 84.dp + nav
    val sheet = rememberBottomSheetScaffoldState()
    BottomSheetScaffold(
        scaffoldState = sheet, sheetPeekHeight = peek, sheetContainerColor = c.bg, containerColor = c.bg, sheetSwipeEnabled = !pick,
        sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), sheetShadowElevation = 12.dp, sheetTonalElevation = 0.dp,
        sheetDragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(44.dp, 5.dp).background(c.line, CircleShape)) },
        sheetContent = {
            val expanded = sheet.bottomSheetState.currentValue == SheetValue.Expanded
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 24.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(countText(visible.size), Modifier.weight(1f), c.text, style = T.h2)
                AnimatedVisibility(expanded, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) { IconBtn(R.drawable.ic_close, stringResource(R.string.cd_close)) { scope.launch { sheet.bottomSheetState.partialExpand() } } }
            }
            LazyColumn(Modifier.fillMaxWidth().height(460.dp)) {
                if (visible.isEmpty()) item { Text(stringResource(R.string.map_empty), Modifier.padding(24.dp), c.sub, style = T.body) }
                items(visible, { it.id }) { p ->
                    Column(Modifier.animateItem()) {
                        PlaceCard(p, m.distance(p), m.isPending(p.id), onFavorite = { m.toggleFavorite(p) }) { m.open(Screen.Detail(p.id)) }
                        Line()
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            MapBox(
                state, m.saved.layer, shown, m.me, Modifier.fillMaxSize(), bottomInset = if (pick) nav else peek,
                onPlace = { if (!pick) m.open(Screen.Detail(it)) },
                onLongPress = { if (!pick) m.open(Screen.Edit(m.newPlace(it), true)) },
            )
            Row(Modifier.statusBarsPadding().padding(14.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
                IconBtn(R.drawable.ic_arrow_left, stringResource(R.string.cd_back), raised = true) { if (pick && !screen.pick) pick = false else m.back() }
                SearchBox(m, Modifier.weight(1f))
                IconBtn(R.drawable.ic_filters, stringResource(R.string.filters), raised = true, tint = if (m.filter.active) c.warn else c.text) { filters = true }
            }
            Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 74.dp, end = 14.dp), Arrangement.spacedBy(10.dp)) {
                Column(Modifier.shadow(6.dp, RoundedCornerShape(12.dp)).background(c.bg, RoundedCornerShape(12.dp))) {
                    IconBtn(R.drawable.ic_plus, stringResource(R.string.cd_zoom_in)) { state.zoomBy(1.0) }
                    Line(Modifier.width(48.dp))
                    IconBtn(R.drawable.ic_minus, stringResource(R.string.cd_zoom_out)) { state.zoomBy(-1.0) }
                }
                IconBtn(R.drawable.ic_layers, stringResource(R.string.map), raised = true) { layers = true }
            }

            AnimatedVisibility(
                state.failed, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 14.dp, top = 74.dp, end = 76.dp),
                enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
            ) {
                Row(Modifier.background(c.bg, RoundedCornerShape(14.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.map_failed), Modifier.weight(1f).padding(vertical = 10.dp), c.text, style = T.small)
                    IconBtn(R.drawable.ic_sync, stringResource(R.string.retry)) { state.attempt++ }
                }
            }

            // The pin's tip is the exact map centre; it lifts while the map moves.
            val lift by animateDpAsState(if (state.moving) 14.dp else 0.dp, spring(.45f, 600f), label = "pin")
            AnimatedVisibility(
                pick, Modifier.align(Alignment.Center).padding(bottom = 40.dp),
                enter = slideInVertically(spring(.5f, 300f)) { -it * 3 } + fadeIn(), exit = scaleOut() + fadeOut(),
            ) { Box(Modifier.graphicsLayer { translationY = 3.dp.toPx() - lift.toPx() }) { Ico(R.drawable.ic_pin_solid, 44.dp, Color(0xFFEA580C)) } }
            val panel = tween<IntOffset>(380, easing = Smooth)
            AnimatedVisibility(pick, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(panel) { it }, exit = slideOutVertically(panel) { it }) {
                Column(
                    Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(c.bg, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).navigationBarsPadding().padding(24.dp, 18.dp),
                ) {
                    Text(state.center.text(), Modifier.padding(bottom = 14.dp), c.text, style = T.h2)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn(stringResource(R.string.pick_here), Modifier.weight(1f)) {
                            val place = m.newPlace(state.center)
                            if (screen.pick) m.replace(Screen.Edit(place, true)) else { pick = false; m.open(Screen.Edit(place, true)) }
                        }
                        RoundBtn(R.drawable.ic_locate, stringResource(R.string.cd_locate), false, c.soft, ::locateOrAsk)
                    }
                }
            }
            AnimatedVisibility(!pick, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 84.dp + nav + 18.dp), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundBtn(R.drawable.ic_locate, stringResource(R.string.cd_locate), false, onClick = ::locateOrAsk)
                    RoundBtn(R.drawable.ic_plus, stringResource(R.string.new_place), true) { pick = true }
                }
            }
        }
    }
    if (filters) FilterSheet(m) { filters = false }
    if (layers) LayerSheet(m, state) { layers = false }
}

@Composable
private fun RoundBtn(icon: Int, label: String, primary: Boolean, bg: Color = if (primary) c.accent else c.bg, onClick: () -> Unit) {
    val press = rememberPress()
    Box(
        Modifier.pressed(press, .88f).padding(3.dp).size(54.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(bg)
            .tap(press, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Ico(icon, 25.dp, if (primary) c.onAccent else c.text) }
}

@Composable
fun SearchBox(m: AppModel, modifier: Modifier = Modifier, raised: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.then(if (raised) Modifier.shadow(6.dp, shape, spotColor = Color.Black.copy(.25f)) else Modifier)
            .background(if (raised) c.bg else c.soft, shape).heightIn(min = 48.dp).padding(start = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(R.drawable.ic_search, 18.dp, c.sub)
        val hint = stringResource(R.string.search_hint)
        BasicTextField(
            m.filter.query, { m.filter = m.filter.copy(query = it) }, Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = hint },
            textStyle = T.body.copy(color = c.text), singleLine = true, cursorBrush = SolidColor(c.text),
            decorationBox = { inner -> Box { if (m.filter.query.isEmpty()) Text(hint, color = c.sub, style = T.body, maxLines = 1); inner() } },
        )
        if (m.filter.query.isNotEmpty()) IconBtn(R.drawable.ic_close, stringResource(R.string.reset)) { m.filter = m.filter.copy(query = "") }
    }
}
