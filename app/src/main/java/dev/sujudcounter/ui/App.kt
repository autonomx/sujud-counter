package dev.sujudcounter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sujudcounter.MainActivity
import dev.sujudcounter.settings.SettingsStore

enum class Screen { START, COUNTER, PRAYER, QIBLA }

/** Minimal back stack: START at the bottom, the current screen on top. */
@Composable
fun SujudApp(activity: MainActivity) {
    val context = LocalContext.current
    val store = remember { SettingsStore.get(context) }
    val settings by store.state.collectAsStateWithLifecycle()
    val stack = rememberSaveable(
        saver = listSaver(save = { it.map(Screen::name) }, restore = { it.map(Screen::valueOf).toMutableStateList() })
    ) { mutableStateListOf(Screen.START) }

    fun go(screen: Screen) { stack.remove(screen); stack.add(screen) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    val request by activity.openRequest
    LaunchedEffect(request) {
        request?.let { go(it); activity.openRequest.value = null }
    }

    BackHandler(enabled = stack.size > 1) { back() }

    when (stack.last()) {
        Screen.START -> StartScreen(
            onStart = { activity.engine.reset(); go(Screen.COUNTER) },
            onOpen = ::go,
            onLanguage = activity::setLanguage,
        )
        Screen.COUNTER -> CounterScreen(
            activity = activity,
            settings = settings,
            store = store,
            onBack = ::back,
            onOpen = ::go,
        )
        Screen.PRAYER -> PrayerScreen(settings = settings, store = store, calendarRequest = activity.calendarRequest, onBack = ::back)
        Screen.QIBLA -> QiblaScreen(compass = activity.compass, settings = settings, store = store, onBack = ::back)
    }
}
