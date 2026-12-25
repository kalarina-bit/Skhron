package cc.skysparkle.skhron.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.Screen

// The system scales durations to zero when animations are turned off.

val Smooth = CubicBezierEasing(.2f, 0f, 0f, 1f)
private const val SCREEN_MS = 380

/** Forward slides in from the right, back reverses it, the editor rises from below. */
fun AnimatedContentTransitionScope<Screen>.screenMotion(forward: Boolean): ContentTransform {
    val move = tween<androidx.compose.ui.unit.IntOffset>(SCREEN_MS, easing = Smooth)
    val show = fadeIn(tween(SCREEN_MS / 2, easing = LinearEasing))
    val hide = fadeOut(tween(SCREEN_MS / 2, easing = LinearEasing))
    val sheet = if (forward) targetState is Screen.Edit else initialState is Screen.Edit
    return when {
        sheet && forward -> (slideInVertically(move) { it / 3 } + show togetherWith fadeOut(tween(SCREEN_MS)) + scaleOut(tween(SCREEN_MS, easing = Smooth), .96f)).apply { targetContentZIndex = 1f }
        sheet -> (fadeIn(tween(SCREEN_MS)) + scaleIn(tween(SCREEN_MS, easing = Smooth), .96f) togetherWith slideOutVertically(move) { it / 3 } + hide).apply { targetContentZIndex = -1f }
        forward -> (slideInHorizontally(move) { it / 3 } + show togetherWith slideOutHorizontally(move) { -it / 6 } + fadeOut(tween(SCREEN_MS))).apply { targetContentZIndex = 1f }
        else -> (slideInHorizontally(move) { -it / 6 } + fadeIn(tween(SCREEN_MS)) togetherWith slideOutHorizontally(move) { it / 3 } + hide).apply { targetContentZIndex = -1f }
    }
}

@Composable fun rememberPress() = remember { MutableInteractionSource() }

/** Shrinks under the finger and springs back. Goes before the background so it scales too. */
@Composable
fun Modifier.pressed(source: InteractionSource, to: Float = .95f): Modifier {
    val down by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) to else 1f, spring(.5f, 900f), label = "press")
    return graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
fun Modifier.tap(source: MutableInteractionSource, enabled: Boolean = true, label: String? = null, onClick: () -> Unit) =
    clickable(source, LocalIndication.current, enabled, label, Role.Button, onClick)

/** Staggered entrance, only the first time a screen is shown. */
@Composable
fun Modifier.appear(order: Int): Modifier {
    var shown by rememberSaveable { mutableStateOf(false) }
    val k by animateFloatAsState(if (shown) 1f else 0f, tween(460, order * 50, Smooth), label = "appear")
    LaunchedEffect(Unit) { shown = true }
    return graphicsLayer { alpha = k; translationY = (1 - k) * 22.dp.toPx() }
}

/** Bounces when value becomes true. */
@Composable
fun Modifier.popWhen(value: Boolean): Modifier {
    val k = remember { Animatable(1f) }
    var before by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value && !before) { k.snapTo(.6f); k.animateTo(1f, spring(.35f, 500f)) }
        before = value
    }
    return graphicsLayer { scaleX = k.value; scaleY = k.value }
}

/** Spins while on and stops after a full turn. */
@Composable
fun Modifier.spinWhile(on: Boolean): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (on) while (true) { a.snapTo(0f); a.animateTo(360f, tween(900, easing = LinearEasing)) }
        else if (a.value % 360f != 0f) a.animateTo(360f, tween(((360 - a.value) * 2.5f).toInt(), easing = FastOutSlowInEasing))
    }
    return graphicsLayer { rotationZ = a.value }
}
