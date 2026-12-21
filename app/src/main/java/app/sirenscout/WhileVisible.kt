package app.sirenscout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProduceStateScope
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope

/*
 * Polling loops on screens. A plain LaunchedEffect keeps running after you leave the app (the
 * screen is only stopped, not gone), and Android kills apps that use CPU in the background.
 * These run [block] only while the screen is showing: cancelled on leaving, started again from
 * the top on coming back (so a loop that refreshes first catches up straight away).
 */

@Composable
fun WhileVisibleEffect(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, *keys) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED, block) }
}

@Composable
fun <T> produceWhileVisible(initial: T, vararg keys: Any?, producer: suspend ProduceStateScope<T>.() -> Unit): State<T> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(initial, lifecycle, *keys) {
        val scope = this
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { scope.producer() }
    }
}
