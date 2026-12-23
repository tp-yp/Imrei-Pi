package com.siduri.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.siduri.app.data.AppSettings
import com.siduri.app.data.AutoRule
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.Prayers
import com.siduri.app.prayer.findPrayer
import com.siduri.app.reminders.Scheduler
import com.siduri.app.ui.CustomPrayersScreen
import com.siduri.app.ui.HomeOrderScreen
import com.siduri.app.ui.HomeScreen
import com.siduri.app.ui.PrayerScreen
import com.siduri.app.ui.ReaderWeb
import com.siduri.app.ui.RulesScreen
import com.siduri.app.ui.SettingsScreen
import com.siduri.app.ui.SiduriTheme
import com.siduri.app.ui.ZmanimScreen
import com.siduri.app.zmanim.sundayFirstDow
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/** Session-only display changes from an auto-open rule. */
data class Overrides(
    val theme: String? = null,
    val fontSize: Int? = null,
    val autoScroll: Boolean? = null,
    val section: String? = null,
) {
    fun apply(s: AppSettings) = s.copy(
        theme = theme ?: s.theme,
        fontSize = fontSize ?: s.fontSize,
        autoScroll = autoScroll ?: s.autoScroll,
    )

    companion object {
        fun of(r: AutoRule) = Overrides(r.theme, r.fontSize, r.autoScroll, r.section)
    }
}

sealed interface Screen {
    data object Home : Screen
    data class Reader(val prayer: Prayer, val overrides: Overrides = Overrides()) : Screen
    data object Settings : Screen
    data object Zmanim : Screen
    data object Rules : Screen
    data object HomeOrder : Screen
    data object CustomPrayers : Screen
}

class MainActivity : ComponentActivity() {

    private lateinit var repo: SettingsRepo
    lateinit var reader: ReaderWeb
        private set
    private val stack = mutableStateListOf<Screen>(Screen.Home)

    /** Set by the reader screen to receive hardware keys (volume / D-pad). */
    var readerKeys: ((KeyEvent) -> Boolean)? = null
    /** While the guide or the changelog is up, keys go to it, not to the reader. */
    private var overlayUp = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repo = SettingsRepo(this)
        reader = ReaderWeb(this)
        handleIntent(intent, fresh = savedInstanceState == null)

        setContent {
            val settings by repo.flow.collectAsState(initial = null)
            val s = settings ?: return@setContent
            val top = stack.last()
            SiduriTheme(if (top is Screen.Reader) top.overrides.apply(s).theme else s.theme, s.uiColor) {
                BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }
                when (top) {
                    Screen.Home -> HomeScreen(
                        settings = s,
                        onOpen = { push(Screen.Reader(it)) },
                        onSettings = { push(Screen.Settings) },
                        onZmanim = { push(Screen.Zmanim) },
                    )
                    is Screen.Reader -> PrayerScreen(
                        activity = this,
                        settings = s,
                        screen = top,
                        repo = repo,
                        onBack = { pop() },
                    )
                    Screen.Settings -> SettingsScreen(
                        settings = s, repo = repo, onBack = { pop() },
                        onRules = { push(Screen.Rules) }, onZmanim = { push(Screen.Zmanim) },
                        onHomeOrder = { push(Screen.HomeOrder) }, onCustom = { push(Screen.CustomPrayers) },
                    )
                    Screen.HomeOrder -> HomeOrderScreen(settings = s, repo = repo, onBack = { pop() })
                    Screen.CustomPrayers -> CustomPrayersScreen(settings = s, repo = repo, onBack = { pop() })
                    Screen.Zmanim -> ZmanimScreen(settings = s, repo = repo, onBack = { pop() })
                    Screen.Rules -> RulesScreen(settings = s, repo = repo, reader = reader, onBack = { pop() })
                }
                // first run: the guide; after an update: what's new
                overlayUp = !s.introSeen || s.seenVersion < BuildConfig.VERSION_CODE
                if (!s.introSeen) {
                    com.siduri.app.ui.IntroScreen(onDone = {
                        val fresh = runCatching {
                            packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
                        }.getOrDefault(false)
                        lifecycleScope.launch {
                            repo.update { it.copy(introSeen = true, seenVersion = if (fresh) BuildConfig.VERSION_CODE else it.seenVersion) }
                        }
                    })
                } else if (s.seenVersion < BuildConfig.VERSION_CODE) {
                    com.siduri.app.ui.ChangelogDialog(since = s.seenVersion, onDismiss = {
                        lifecycleScope.launch { repo.update { it.copy(seenVersion = BuildConfig.VERSION_CODE) } }
                    })
                }
            }
        }
        lifecycleScope.launch { Scheduler.rescheduleAll(this@MainActivity) }
    }

    private var stoppedAt = 0L

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    /** Coming back to the app after a while counts as a new launch for auto-open rules. */
    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 3 * 60_000 && stack.last() == Screen.Home) {
            val settings = repo.getBlocking()
            val rule = matchingRule(settings)
            val p = rule?.let { findPrayer(settings, it.prayerId) }
            if (rule != null && p != null) stack.add(Screen.Reader(p, Overrides.of(rule)))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent, fresh = true)
    }

    private fun push(s: Screen) { stack.add(s) }
    private fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else finish() }

    /** Widget / notification links, then auto-open rules for a plain launch. */
    private fun handleIntent(intent: Intent?, fresh: Boolean) {
        if (!fresh) return
        val settings = repo.getBlocking()
        val explicit = intent?.getStringExtra(EXTRA_PRAYER)
        val prayer: Prayer? = when {
            explicit == CURRENT -> Prayers.byId(DayModel.compute(settings).current)
            explicit != null -> findPrayer(settings, explicit)
            else -> null
        }
        if (prayer != null && !DayModel.compute(settings).isForbidden(prayer)) {
            stack.clear(); stack.add(Screen.Home); stack.add(Screen.Reader(prayer))
            return
        }
        if (intent?.action == Intent.ACTION_MAIN) {
            val rule = matchingRule(settings)
            val p = rule?.let { findPrayer(settings, it.prayerId) }
            stack.clear(); stack.add(Screen.Home)
            if (rule != null && p != null) stack.add(Screen.Reader(p, Overrides.of(rule)))
        }
    }

    private fun matchingRule(s: AppSettings): AutoRule? {
        val now = ZonedDateTime.now()
        val dow = now.toLocalDate().sundayFirstDow()
        val min = now.hour * 60 + now.minute
        val day = DayModel.compute(s)
        return s.rules.firstOrNull { r ->
            r.matches(dow, min) && findPrayer(s, r.prayerId)?.let { !day.restDay && !day.isForbidden(it) } == true
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val h = readerKeys
        if (h != null && !overlayUp && h(event)) return true
        return super.dispatchKeyEvent(event)
    }

    fun setReaderWindow(active: Boolean, keepOn: Boolean, fullScreen: Boolean) {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        if (active && fullScreen) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
        if (active && keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val EXTRA_PRAYER = "prayer"
        const val CURRENT = "current"

        fun intentFor(context: Context, prayerId: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_PRAYER, prayerId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
