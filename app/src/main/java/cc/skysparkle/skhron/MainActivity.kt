package cc.skysparkle.skhron

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import cc.skysparkle.skhron.ui.AccountScreen
import cc.skysparkle.skhron.ui.DetailScreen
import cc.skysparkle.skhron.ui.EditScreen
import cc.skysparkle.skhron.ui.HomeScreen
import cc.skysparkle.skhron.ui.ListScreen
import cc.skysparkle.skhron.ui.LoginScreen
import cc.skysparkle.skhron.ui.MapScreen
import cc.skysparkle.skhron.ui.MapState
import cc.skysparkle.skhron.ui.SkhronTheme
import cc.skysparkle.skhron.ui.T
import cc.skysparkle.skhron.ui.c
import cc.skysparkle.skhron.ui.screenMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onStart() { super.onStart(); model.startLocation() }
    override fun onStop() { super.onStop(); model.stopLocation() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SkhronTheme(model.saved.theme) {
                val dark = c.dark
                LaunchedEffect(dark) {
                    val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0x66000000)
                    enableEdgeToEdge(style, style)
                }
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(Unit) { model.messages.collect { snack.showSnackbar(it) } }
                val mapState = remember { MapState(model.me ?: model.places.firstOrNull()?.point, 9.0) }
                val holder = rememberSaveableStateHolder()
                val current = model.stack.last()
                val seek = remember { SeekableTransitionState(current) }
                val visited = remember { mutableSetOf<String>() }

                // The back gesture drags the screen; cancelling puts it back.
                PredictiveBackHandler(model.stack.size > 1) { gesture ->
                    val under = model.stack[model.stack.lastIndex - 1]
                    try {
                        gesture.collect { seek.seekTo(it.progress, under) }
                        model.back()
                    } catch (e: CancellationException) {
                        withContext(NonCancellable) { seek.animateTo(model.stack.last()) }
                        throw e
                    }
                }
                LaunchedEffect(current) {
                    seek.animateTo(current)
                    // Closed screens start fresh next time.
                    val alive = model.stack.map { it.toString() }.toSet()
                    (visited - alive).forEach { holder.removeState(it); visited -= it }
                }

                Box(Modifier.fillMaxSize().background(c.bg)) {
                    rememberTransition(seek, "screen").AnimatedContent(
                        transitionSpec = { screenMotion(targetState is Screen.Edit || initialState in model.stack && model.stack.lastIndexOf(targetState) > model.stack.lastIndexOf(initialState)) },
                    ) { screen ->
                        visited += screen.toString()
                        holder.SaveableStateProvider(screen.toString()) {
                            Box(Modifier.fillMaxSize().background(c.bg)) {
                                when (screen) {
                                    Screen.Home -> HomeScreen(model)
                                    is Screen.Map -> MapScreen(model, mapState, screen)
                                    is Screen.Places -> ListScreen(model, screen.favorites)
                                    is Screen.Detail -> DetailScreen(model, screen.id)
                                    is Screen.Edit -> EditScreen(model, screen.place, screen.isNew)
                                    Screen.Login -> LoginScreen(model)
                                    Screen.Account -> AccountScreen(model)
                                }
                            }
                        }
                    }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(12.dp)) {
                        Snackbar(shape = RoundedCornerShape(14.dp), containerColor = c.accent, contentColor = c.onAccent) { Text(it.visuals.message, style = T.body) }
                    }
                }
            }
        }
    }
}
