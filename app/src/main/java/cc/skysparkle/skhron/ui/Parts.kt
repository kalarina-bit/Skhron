package cc.skysparkle.skhron.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.Access
import cc.skysparkle.skhron.Place
import cc.skysparkle.skhron.PlaceType
import cc.skysparkle.skhron.R
import java.util.Locale

@Composable
fun Ico(@DrawableRes id: Int, size: Dp = 20.dp, tint: Color = c.text) = Icon(painterResource(id), null, Modifier.size(size), tint)

@Composable
fun Line(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(c.line))

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = c.sub) = Text(text, modifier, color, style = T.label)

/** Icon button; raised is for buttons over the map. */
@Composable
fun IconBtn(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, raised: Boolean = false, tint: Color = c.text, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val press = rememberPress()
    Box(
        modifier.pressed(press, .86f).size(48.dp).then(if (raised) Modifier.shadow(6.dp, shape, spotColor = Color.Black.copy(.25f)) else Modifier)
            .clip(shape).background(if (raised) c.bg else Color.Transparent)
            .tap(press, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Ico(icon, 22.dp, tint) }
}

@Composable
fun Btn(
    text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, primary: Boolean = true,
    enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val press = rememberPress()
    val fg = (if (primary) c.onAccent else c.text).copy(alpha = if (enabled) 1f else .5f)
    Row(
        modifier.pressed(press).heightIn(min = 52.dp).clip(shape).background(if (primary) c.accent.copy(alpha = if (enabled) 1f else .35f) else c.bg)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.line, shape))
            .tap(press, enabled && !busy, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), fg, 2.dp)
        else {
            if (icon != null) { Ico(icon, 18.dp, fg); Spacer(Modifier.width(9.dp)) }
            Text(text, color = fg, style = T.button, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val press = rememberPress()
    val bg by animateColorAsState(if (on) c.accent else c.bg, label = "chip")
    val fg by animateColorAsState(if (on) c.onAccent else c.text, label = "chip text")
    Row(
        modifier.pressed(press).heightIn(min = 40.dp).clip(CircleShape).background(bg).border(1.dp, if (on) c.accent else c.line, CircleShape)
            .tap(press, onClick = onClick).semantics { selected = on }.padding(horizontal = 15.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Ico(icon, 17.dp, fg); Spacer(Modifier.width(7.dp)) }
        Text(text, color = fg, style = T.small.copy(fontWeight = T.label.fontWeight), maxLines = 1)
    }
}

@Composable
fun TypeBadge(type: PlaceType, modifier: Modifier = Modifier) = Row(
    modifier.background(c.soft, RoundedCornerShape(8.dp)).padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Ico(type.icon, 17.dp, type.tint)
    Spacer(Modifier.width(6.dp))
    Text(stringResource(type.label), color = c.text, style = T.small.copy(fontWeight = T.title.fontWeight), maxLines = 1)
}

@Composable
fun TypeCell(type: PlaceType, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val press = rememberPress()
    val bg by animateColorAsState(if (on) c.accent else c.bg, label = "cell")
    Column(
        modifier.pressed(press).clip(shape).background(bg).border(1.dp, if (on) c.accent else c.line, shape)
            .tap(press, onClick = onClick).semantics { selected = on }.padding(12.dp, 11.dp).popWhen(on),
    ) {
        Ico(type.icon, 24.dp, if (on) c.onAccent else type.tint)
        Text(stringResource(type.label), Modifier.padding(top = 6.dp), if (on) c.onAccent else c.text, style = T.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TypeGrid(selected: Set<String>, onClick: (PlaceType) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PlaceType.entries.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { t -> TypeCell(t, t.key in selected, Modifier.weight(1f)) { onClick(t) } }
        }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, hint: String = "", note: String? = null, error: Boolean = false,
    singleLine: Boolean = true, minLines: Int = 1, keyboard: KeyboardOptions = KeyboardOptions.Default, visual: VisualTransformation = VisualTransformation.None,
) = Column(modifier) {
    if (label != null) Label(label, Modifier.padding(bottom = 8.dp))
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { if (label != null) contentDescription = label },
        textStyle = T.body.copy(color = c.text), singleLine = singleLine, minLines = minLines, keyboardOptions = keyboard,
        visualTransformation = visual, cursorBrush = SolidColor(c.text),
        decorationBox = { inner ->
            Box(Modifier.border(1.dp, if (error) c.warn else c.line, shape).heightIn(min = 52.dp).padding(16.dp, 15.dp)) {
                if (value.isEmpty()) Text(hint, color = c.sub, style = T.body)
                inner()
            }
        },
    )
    if (note != null) Text(note, Modifier.padding(top = 7.dp), if (error) c.warn else c.sub, style = T.small)
}

@Composable
fun MenuRow(@DrawableRes icon: Int, title: String, modifier: Modifier = Modifier, hint: String? = null, arrow: Boolean = true, spin: Boolean = false, onClick: () -> Unit) {
    val press = rememberPress()
    Row(
        modifier.fillMaxWidth().tap(press, onClick = onClick).pressed(press, .97f).padding(horizontal = 24.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).background(c.soft, RoundedCornerShape(14.dp)), Alignment.Center) { Box(Modifier.spinWhile(spin)) { Ico(icon, 24.dp) } }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = c.text, style = T.title)
            if (hint != null) Text(hint, color = c.sub, style = T.small)
        }
        if (arrow) Ico(R.drawable.ic_arrow_right, 20.dp)
    }
}

@Composable
fun Empty(@DrawableRes art: Int, text: String) = Column(Modifier.fillMaxWidth().padding(24.dp).appear(0), horizontalAlignment = Alignment.CenterHorizontally) {
    Art(art, Modifier.fillMaxWidth().height(260.dp))
    Text(text, Modifier.padding(top = 18.dp), c.sub, style = T.body, textAlign = TextAlign.Center)
}

@Composable
fun Art(@DrawableRes art: Int, modifier: Modifier) = Box(modifier.background(Ink, RoundedCornerShape(28.dp)).border(1.dp, if (c.dark) c.line else Ink, RoundedCornerShape(28.dp)), Alignment.Center) {
    Image(painterResource(art), null, Modifier.fillMaxSize().padding(26.dp))
}

/** The logo's black, the same in both themes. */
val Ink = Color(0xFF0A0A0A)

@Composable
fun TopBar(title: String, onBack: () -> Unit, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconBtn(R.drawable.ic_arrow_left, stringResource(R.string.cd_back), onClick = onBack)
    Column(Modifier.weight(1f).padding(start = 4.dp)) {
        if (title.isNotEmpty()) Text(title, color = c.text, style = T.title)
        if (subtitle != null) Text(subtitle, color = c.sub, style = T.small)
    }
    actions()
}

@Composable
fun Confirm(title: String, text: String?, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismiss, containerColor = c.bg, shape = RoundedCornerShape(24.dp),
    title = { Text(title, color = c.text, style = T.h2) },
    text = text?.let { { Text(it, color = c.sub, style = T.body) } },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action, color = c.warn, style = T.button) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.text, style = T.button) } },
)

@Composable
fun kmText(km: Double) = when {
    km < 1 -> stringResource(R.string.meters, (km * 1000).toInt())
    km < 10 -> stringResource(R.string.km, String.format(Locale.getDefault(), "%.1f", km))
    else -> stringResource(R.string.km, "%d".format(km.toInt()))
}

@Composable fun countText(n: Int) = pluralStringResource(R.plurals.places, n, n)

@Composable
fun PlaceCard(p: Place, distance: Double?, pending: Boolean, modifier: Modifier = Modifier, onFavorite: () -> Unit, onClick: () -> Unit) {
    val press = rememberPress()
    Column(modifier.fillMaxWidth().tap(press, onClick = onClick).pressed(press, .98f).padding(start = 24.dp, end = 12.dp, top = 10.dp, bottom = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(PlaceType.of(p.type))
            if (pending) Label(stringResource(R.string.pending), Modifier.padding(start = 10.dp), c.warn)
            Spacer(Modifier.weight(1f))
            FavBtn(p.favorite, onFavorite)
        }
        Text(p.title, Modifier.padding(top = 4.dp, bottom = 9.dp, end = 12.dp), c.text, style = T.h2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Fact(R.drawable.ic_type_entrance, stringResource(Access.of(p.access).label))
            Fact(R.drawable.ic_warning, "${p.danger}/5")
            if (distance != null) Fact(R.drawable.ic_pin, kmText(distance))
        }
    }
}

@Composable
private fun Fact(@DrawableRes icon: Int, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Ico(icon, 17.dp, c.sub)
    Text(text, Modifier.padding(start = 5.dp), c.sub, style = T.small, maxLines = 1)
}

@Composable
fun FavBtn(on: Boolean, onClick: () -> Unit) =
    IconBtn(if (on) R.drawable.ic_heart_fill else R.drawable.ic_heart, stringResource(R.string.favorites), Modifier.popWhen(on).semantics { selected = on }, onClick = onClick)
