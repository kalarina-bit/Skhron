package cc.skysparkle.skhron.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.PlaceType
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(m: AppModel, favorites: Boolean) {
    var filters by remember { mutableStateOf(false) }
    val f = m.filter
    val shown = remember(m.places, f, m.me, favorites) { f.apply(if (favorites) m.places.filter { it.favorite } else m.places, m.me, m.user?.id) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(if (favorites) R.string.favorites else R.string.list), m::back, countText(shown.size)) {
            IconBtn(R.drawable.ic_filters, stringResource(R.string.filters), tint = if (f.active) c.warn else c.text) { filters = true }
        }
        SearchBox(m, Modifier.padding(horizontal = 16.dp), raised = false)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.filter_all), f.types.isEmpty() && !f.mine) { m.filter = f.copy(types = emptySet(), mine = false) }
            Chip(stringResource(R.string.filter_mine), f.mine) { m.filter = f.copy(mine = !f.mine) }
            // Only types in use.
            val used = remember(m.places) { m.places.map { it.type }.toSet() }
            PlaceType.entries.filter { it.key in used }.forEach { t ->
                Chip(stringResource(t.label), t.key in f.types, icon = t.icon) { m.filter = f.copy(types = if (t.key in f.types) f.types - t.key else f.types + t.key) }
            }
        }
        Line()
        PullToRefreshBox(m.syncing, m::sync, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)) {
                if (shown.isEmpty()) item {
                    when {
                        favorites && m.places.none { it.favorite } -> Empty(R.drawable.art_empty, stringResource(R.string.favorites_empty))
                        m.places.isEmpty() && m.online == false -> Empty(R.drawable.art_offline, stringResource(R.string.err_offline))
                        else -> Empty(R.drawable.art_search, stringResource(R.string.list_empty))
                    }
                }
                items(shown, { it.id }) { p ->
                    Column(Modifier.animateItem()) {
                        PlaceCard(p, m.distance(p), m.isPending(p.id), onFavorite = { m.toggleFavorite(p) }) { m.open(Screen.Detail(p.id)) }
                        Line()
                    }
                }
            }
        }
    }
    if (filters) FilterSheet(m) { filters = false }
}
