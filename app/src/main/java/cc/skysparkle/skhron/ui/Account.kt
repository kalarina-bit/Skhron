package cc.skysparkle.skhron.ui

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import cc.skysparkle.skhron.AppModel
import cc.skysparkle.skhron.BuildConfig
import cc.skysparkle.skhron.R
import cc.skysparkle.skhron.Report
import cc.skysparkle.skhron.Screen
import cc.skysparkle.skhron.ThemeMode
import cc.skysparkle.skhron.gpx
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(m: AppModel) {
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf(m.saved.server) }
    var choosing by rememberSaveable { mutableStateOf(m.saved.info == null) }
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var invite by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun run(block: suspend () -> Unit) { busy = true; scope.launch { block(); busy = false } }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar("", m::back)
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp, 8.dp).animateContentSize(), Arrangement.spacedBy(20.dp)) {
            Art(R.drawable.art_login, Modifier.fillMaxWidth().height(230.dp).appear(0))
            Text(stringResource(R.string.login_title), Modifier.appear(1), c.text, style = T.serif)

            if (choosing) {
                Field(address, { address = it }, label = stringResource(R.string.server), hint = "skhron.example.org", keyboard = KeyboardOptions(KeyboardCapitalization.None, false, KeyboardType.Uri))
                Btn(stringResource(R.string.connect), Modifier.fillMaxWidth(), enabled = address.isNotBlank(), busy = busy) { run { if (m.connect(address)) choosing = false } }
                return@Column
            }
            Column {
                Label(stringResource(R.string.server))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.saved.info?.name.orEmpty(), color = c.text, style = T.title)
                        Text(m.saved.server, color = c.sub, style = T.small)
                    }
                    Btn(stringResource(R.string.change), primary = false) { choosing = true }
                }
                if (m.saved.server.startsWith("http://")) Text(stringResource(R.string.server_http), Modifier.padding(top = 6.dp), c.warn, style = T.small)
            }
            Row(Modifier.fillMaxWidth().background(c.soft, RoundedCornerShape(14.dp)).padding(4.dp)) {
                listOf(false to R.string.tab_login, true to R.string.tab_register).forEach { (v, label) ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (register == v) c.bg else c.soft).clickable { register = v }.heightIn(min = 44.dp), Alignment.Center,
                    ) { Text(stringResource(label), color = if (register == v) c.text else c.sub, style = T.button) }
                }
            }
            val mode = m.saved.info?.registration
            if (register && mode == "closed") { Text(stringResource(R.string.err_closed), color = c.sub, style = T.body); return@Column }
            Field(name, { name = it.take(32) }, label = stringResource(R.string.name), keyboard = KeyboardOptions(autoCorrectEnabled = false))
            Field(
                password, { password = it }, label = stringResource(R.string.password), note = if (register) stringResource(R.string.password_hint) else null,
                visual = PasswordVisualTransformation(), keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
            )
            if (register && mode == "invite") Field(invite, { invite = it }, label = stringResource(R.string.invite), note = stringResource(R.string.invite_hint), keyboard = KeyboardOptions(KeyboardCapitalization.Characters, false))
            Btn(
                stringResource(if (register) R.string.tab_register else R.string.tab_login), Modifier.fillMaxWidth(),
                enabled = name.trim().length >= 2 && password.length >= (if (register) 8 else 1), busy = busy,
            ) { run { m.ask { if (register) m.api.register(name, password, invite) else m.api.login(name, password) }?.let { m.back(); m.signedIn(it) } } }
        }
    }
}

@Composable
fun AccountScreen(m: AppModel) {
    val user = m.user
    if (user == null) { LaunchedEffect(Unit) { m.back() }; return }
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var logout by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var complaints by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.account), m::back)
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Column(Modifier.padding(24.dp, 12.dp)) {
                if (user.admin) Label(stringResource(R.string.admin))
                Text(user.name, color = c.text, style = T.hero)
                Text(m.saved.server, color = c.sub, style = T.body)
            }
            MenuRow(R.drawable.ic_sync, stringResource(R.string.sync_now), hint = statusText(m), arrow = false, spin = m.syncing) { m.sync() }
            Line()
            MenuRow(R.drawable.ic_export, stringResource(R.string.export_gpx)) {
                val file = File(context.cacheDir, "shared/skhron.gpx").apply { parentFile!!.mkdirs(); writeText(gpx(m.places)) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/gpx+xml").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
            }
            Line()
            if (user.admin) {
                MenuRow(R.drawable.ic_ticket, stringResource(R.string.make_invite)) {
                    scope.launch { m.ask { m.api.invite() }?.let { context.shareText(resources.getString(R.string.invite_message, m.saved.server, it)) } }
                }
                Line()
                MenuRow(R.drawable.ic_flag, stringResource(R.string.complaints)) { complaints = true }
                Line()
            }
            Label(stringResource(R.string.theme), Modifier.padding(start = 24.dp, top = 20.dp, bottom = 10.dp))
            Row(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { t -> Chip(stringResource(t.label), m.saved.theme == t) { m.setTheme(t) } }
            }
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(10.dp)) {
                Btn(stringResource(R.string.logout), Modifier.fillMaxWidth(), R.drawable.ic_logout, primary = false) { logout = true }
                Text(stringResource(R.string.delete_account), Modifier.align(Alignment.CenterHorizontally).clickable { delete = true }.padding(14.dp), c.warn, style = T.small)
                Label(BuildConfig.VERSION_NAME, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
    if (logout) Confirm(stringResource(R.string.logout_q), stringResource(R.string.logout_text), stringResource(R.string.logout), { logout = false }) { m.logout() }
    if (complaints) ComplaintsSheet(m) { complaints = false }
    if (delete) Sheet({ delete = false }) {
        var password by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        Column(Modifier.navigationBarsPadding().imePadding().padding(24.dp, 4.dp, 24.dp, 20.dp), Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.delete_account), color = c.text, style = T.h2)
            Text(stringResource(R.string.delete_account_text), color = c.sub, style = T.body)
            Field(password, { password = it }, label = stringResource(R.string.password), visual = PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
            Btn(stringResource(R.string.delete), Modifier.fillMaxWidth(), enabled = password.isNotEmpty(), busy = busy) { busy = true; scope.launch { m.deleteAccount(password); busy = false } }
        }
    }
}

@Composable
private fun ComplaintsSheet(m: AppModel, onClose: () -> Unit) = Sheet(onClose) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Report>?>(null) }
    LaunchedEffect(Unit) { list = m.ask { m.api.reports() } }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp, 4.dp, 24.dp, 20.dp)) {
        Text(stringResource(R.string.complaints), Modifier.padding(bottom = 8.dp), c.text, style = T.h2)
        if (list?.isEmpty() == true) Text(stringResource(R.string.complaints_empty), color = c.sub, style = T.body)
        list?.forEach { r ->
            Column(Modifier.padding(vertical = 12.dp)) {
                Text(r.placeTitle, color = c.text, style = T.title)
                Text(r.reason, Modifier.padding(vertical = 3.dp), c.text, style = T.body)
                Label("${r.userName} · ${timeAgo(r.createdAt)}".uppercase())
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                    Btn(stringResource(R.string.open), Modifier.weight(1f), primary = false) { onClose(); m.open(Screen.Detail(r.placeId)) }
                    Btn(stringResource(R.string.resolve), Modifier.weight(1f), primary = false) { scope.launch { if (m.ask { m.api.closeReport(r.id) } != null) list = list?.filter { it.id != r.id } } }
                }
            }
            Line()
        }
    }
}
