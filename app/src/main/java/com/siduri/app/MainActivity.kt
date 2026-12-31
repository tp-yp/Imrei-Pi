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
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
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
    val brightness: Int? = null,
    val dim: Int? = null,
) {
    fun apply(s: AppSettings) = s.copy(
        theme = theme ?: s.theme,
        fontSize = fontSize ?: s.fontSize,
        autoScroll = autoScroll ?: s.autoScroll,
        readerBrightness = brightness ?: s.readerBrightness,
        readerDim = dim ?: s.readerDim,
    )

    companion object {
        fun of(r: AutoRule) = Overrides(r.theme, r.fontSize, r.autoScroll, r.section, r.brightness, r.dim)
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
        // a ringer mode left changed by a prayer when the app was closed comes back now
        com.siduri.app.ui.QuietMode.leave(this)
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
                        onOpen = { push(readerFor(s, it)) },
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
                // after an update: what's new (a new install starts with nothing to show)
                val fresh = remember {
                    runCatching { packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }
                        .getOrDefault(false)
                }
                val showChangelog = s.seenVersion < BuildConfig.VERSION_CODE && !(fresh && s.seenVersion == 0)
                if (s.seenVersion == 0 && fresh) LaunchedEffect(Unit) { repo.update { it.copy(seenVersion = BuildConfig.VERSION_CODE) } }
                overlayUp = showChangelog
                if (showChangelog) {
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
        intent?.getIntExtra(com.siduri.app.reminders.ReminderActions.EXTRA_NOTIF, 0)?.takeIf { it != 0 }
            ?.let { androidx.core.app.NotificationManagerCompat.from(this).cancel(it) }
        val settings = repo.getBlocking()
        val explicit = intent?.getStringExtra(EXTRA_PRAYER)
        val prayer: Prayer? = when {
            explicit == CURRENT -> Prayers.byId(DayModel.compute(settings).current)
            explicit != null -> findPrayer(settings, explicit)
            else -> null
        }
        if (prayer != null && !DayModel.compute(settings).isForbidden(prayer)) {
            stack.clear(); stack.add(Screen.Home); stack.add(readerFor(repo.getBlocking(), prayer))
            return
        }
        if (intent?.action == Intent.ACTION_MAIN) {
            val rule = matchingRule(settings)
            val p = rule?.let { findPrayer(settings, it.prayerId) }
            // Coming back by the app's icon in the middle of a prayer: it stays open where it was, and the
            // auto-scroll goes on, as when coming back from the recent apps. A rule for another prayer still opens.
            val open = (stack.last() as? Screen.Reader)?.prayer
            if (open != null && staysOpen(if (stoppedAt > 0) System.currentTimeMillis() - stoppedAt else 0, p != null && p.id != open.id) &&
                !DayModel.compute(settings).isForbidden(open)) return
            stack.clear(); stack.add(Screen.Home)
            if (rule != null && p != null) stack.add(Screen.Reader(p, Overrides.of(rule)))
        }
    }

    /** Opening a prayer: the rule for it now (hourly first, then one without hours) sets the section and display. */
    private fun readerFor(s: AppSettings, p: Prayer): Screen.Reader {
        if (p.id.startsWith("bm:")) {
            val b = s.bookmarks.firstOrNull { "bm:${it.id}" == p.id }
            val target = b?.let { findPrayer(s, it.prayerId) }
            if (b != null && target != null) return Screen.Reader(target, Overrides(section = b.section))
        }
        val now = ZonedDateTime.now()
        val rule = AutoRule.forPrayer(s.rules, p.id, now.toLocalDate().sundayFirstDow(), now.hour * 60 + now.minute)
        return Screen.Reader(p, rule?.let { Overrides.of(it) } ?: Overrides())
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

    /** [statusBar]: full screen hides only the navigation bar, and the device's status bar stays. */
    fun setReaderWindow(active: Boolean, keepOn: Boolean, fullScreen: Boolean, statusBar: Boolean = false) {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        if (active && fullScreen) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (statusBar) {
                c.show(WindowInsetsCompat.Type.statusBars())
                c.hide(WindowInsetsCompat.Type.navigationBars())
            } else c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
        if (!active) setBrightness(0)
        if (active && keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Dark icons in the status bar (for a light page). Returns what it was before. */
    fun setDarkStatusIcons(on: Boolean): Boolean {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        return c.isAppearanceLightStatusBars.also { c.isAppearanceLightStatusBars = on }
    }

    /** Screen brightness for the prayer, percent; 0 = as the device. */
    fun setBrightness(percent: Int) {
        val lp = window.attributes
        lp.screenBrightness = if (percent <= 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else percent.coerceIn(1, 100) / 100f
        window.attributes = lp
    }

    companion object {
        const val EXTRA_PRAYER = "prayer"
        const val CURRENT = "current"
        private const val AWAY_SHORT = 3 * 60_000L    // as in onStart: longer than this is a new launch
        private const val AWAY_LONG = 30 * 60_000L    // a phone call and the like

        /** Whether an open prayer stays when the app is opened by its icon, [awayMs] after leaving it. */
        fun staysOpen(awayMs: Long, otherByRule: Boolean): Boolean = awayMs < if (otherByRule) AWAY_SHORT else AWAY_LONG

        fun intentFor(context: Context, prayerId: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_PRAYER, prayerId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
