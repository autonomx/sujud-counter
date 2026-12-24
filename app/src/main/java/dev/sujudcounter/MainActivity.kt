package dev.sujudcounter

import android.app.LocaleManager
import android.content.Intent
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import dev.sujudcounter.calendar.EventAlarms
import dev.sujudcounter.detect.CounterEngine
import dev.sujudcounter.prayer.PrayerAlarms
import dev.sujudcounter.qibla.Compass
import dev.sujudcounter.ui.Screen
import dev.sujudcounter.ui.SujudApp
import dev.sujudcounter.ui.SujudTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    lateinit var engine: CounterEngine
        private set
    lateinit var compass: Compass
        private set

    /** Screen requested by a notification tap. */
    val openRequest = mutableStateOf<Screen?>(null)

    /** Day to show in the calendar, requested by an occasion reminder. */
    val calendarRequest = mutableStateOf<LocalDate?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        engine = CounterEngine(this)
        compass = Compass(this)
        PrayerAlarms.reschedule(this)
        EventAlarms.reschedule(this)
        handleOpen(intent)
        setContent {
            SujudTheme { SujudApp(this) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    override fun onDestroy() {
        engine.shutdown()
        super.onDestroy()
    }

    private fun handleOpen(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_OPEN)) {
            OPEN_PRAYER -> openRequest.value = Screen.PRAYER
            OPEN_CALENDAR -> {
                calendarRequest.value = intent.getStringExtra(EXTRA_DATE)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                openRequest.value = Screen.PRAYER
            }
        }
    }

    /** Per-app language (Android 13+); the activity is recreated in the new language. */
    fun setLanguage(tag: String) {
        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_PRAYER = "prayer"
        const val OPEN_CALENDAR = "calendar"
        const val EXTRA_DATE = "date"
    }
}
