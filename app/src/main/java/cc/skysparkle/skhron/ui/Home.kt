package cc.skysparkle.skhron.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Screen
import cc.skysparkle.skhron.distanceKm
import cc.skysparkle.skhron.point

@Composable
fun HomeScreen(m: AppModel) = Column(Modifier.fillMaxSize().systemBarsPadding()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.SpaceBetween) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).background(Ink, RoundedCornerShape(11.dp)).border(1.dp, if (c.dark) c.line else Ink, RoundedCornerShape(11.dp)), Alignment.Center) {
                    Image(painterResource(R.drawable.logo), null, Modifier.size(30.dp))
                }
                Text(stringResource(R.string.app_name), Modifier.weight(1f).padding(start = 10.dp), c.text, style = T.title)
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { m.open(if (m.user == null) Screen.Login else Screen.Account) }
                        .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Label(m.user?.name?.uppercase() ?: stringResource(R.string.sign_in), color = c.text)
                    Ico(R.drawable.ic_user, 17.dp)
                }
            }
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.home_title_1)); append("\n")
                    withStyle(SpanStyle(color = c.sub)) { append(stringResource(R.string.home_title_2)) }
                },
                Modifier.padding(start = 24.dp, end = 16.dp, top = 28.dp, bottom = 20.dp).appear(0), c.text, style = T.hero,
            )
            Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp).appear(1), Arrangement.spacedBy(32.dp)) {
                Stat(m.places.size, R.string.home_places)
                Stat(m.places.count { m.isMine(it) }, R.string.home_mine)
                m.me?.let { me -> Stat(m.places.count { distanceKm(me, it.point) <= 10 }, R.string.home_near) }
            }
            MenuRow(R.drawable.ic_map, stringResource(R.string.map), Modifier.padding(top = 14.dp).appear(2)) { m.open(Screen.Map()) }
            Line()
            MenuRow(R.drawable.ic_list, stringResource(R.string.list), Modifier.appear(3)) { m.open(Screen.Places()) }
            Line()
            MenuRow(R.drawable.ic_heart, stringResource(R.string.favorites), Modifier.appear(4)) { m.open(Screen.Places(favorites = true)) }
        }
        Btn(stringResource(R.string.new_place), Modifier.padding(24.dp, 20.dp).fillMaxWidth().appear(5), R.drawable.ic_pin) { m.open(Screen.Map(pick = true)) }
    }
    Line()
    Row(Modifier.fillMaxWidth().clickable { if (m.user == null) m.open(Screen.Login) else m.sync() }.padding(24.dp, 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(statusText(m).uppercase(), Modifier.weight(1f), if (m.saved.server.isNotEmpty() && (m.saved.pendingCount > 0 || m.online == false)) c.warn else c.sub)
        Box(Modifier.spinWhile(m.syncing)) { Ico(if (m.online == false && !m.syncing) R.drawable.ic_cloud_off else R.drawable.ic_sync, 18.dp, c.sub) }
    }
}

/** One line about the connection and unsent places. */
@Composable
fun statusText(m: AppModel): String {
    val pending = if (m.saved.pendingCount > 0) stringResource(R.string.status_pending, m.saved.pendingCount) else null
    val state = when {
        m.saved.server.isEmpty() -> return stringResource(R.string.status_local)
        m.syncing -> stringResource(R.string.status_syncing)
        m.online == false -> stringResource(R.string.status_offline)
        pending == null && m.saved.syncedAt > 0 -> stringResource(R.string.status_ok) + " · " + timeAgo(m.saved.syncedAt)
        pending == null -> stringResource(R.string.status_local)
        else -> null
    }
    return listOfNotNull(state, pending).joinToString(" · ")
}

@Composable
private fun Stat(n: Int, label: Int) = Column {
    AnimatedContent(n, transitionSpec = { slideInVertically { it / 2 } + fadeIn() togetherWith slideOutVertically { -it / 2 } + fadeOut() }, label = "stat") {
        Text("$it", color = c.text, style = T.h1)
    }
    Label(stringResource(label))
}
