package com.siduri.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Everything the user can set. Colors are ARGB ints; 0 means "theme default". */
data class AppSettings(
    // תצוגה
    val theme: String = "system",          // system | light | dark
    val fontSize: Int = 22,
    val fontFamily: String = "Frank Ruhl Libre",
    val textColor: Int = 0,
    val instrColor: Int = 0,
    val lineHeight: Float = 1.5f,
    val align: String = "right",           // right | justify
    val nikud: Boolean = true,
    val teamim: Boolean = true,
    val divineName: String = "yy",         // yy | yedovid | hashem | source
    val margin: Int = 6,
    val fontFile: String = "",            // a font file from the device (absolute path); overrides fontFamily
    val keepScreenOn: Boolean = true,
    val fullScreen: Boolean = true,
    val dynamicColor: Boolean = false,     // legacy; replaced by uiColor = "system"
    val uiColor: String = "gold",          // interface colors: a preset name, or "system" (Material You)
    val clock: Boolean = true,             // small clock in the corner in full screen
    val statusBar: Boolean = false,        // full screen keeps the device's status bar, instead of the clock
    val reminderSound: String = "alarm",   // alarm | notification | silent | a ringtone URI
    // שמירת ערנות: vibrate when the reader has not moved for a while
    val alert: Boolean = false,
    val introSeen: Boolean = false,        // the first-run guide was shown
    val seenVersion: Int = 0,              // last versionCode whose changelog was shown
    val alertMinutes: Int = 3,
    val alertSeconds: Int = 5,
    val alertAll: Boolean = true,              // false: only the prayers in alertPrayers
    val alertPrayers: Set<String> = emptySet(),
    val alertAuto: Boolean = true,             // count during auto-scroll too
    // תהילים יומי
    val tehillimMode: String = "month",    // month | week | books | chapters
    val tehillimPerDay: Int = 5,           // for "chapters"
    val tehillimDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6),  // days counted in books/chapters: 1 = Sunday … 7 = Shabbat
    val tehillimYomTov: Boolean = false,   // count Yom Tov days (on a weekday) too
    val tehillimStart: Long = 0,           // epoch day the books/chapters cycle starts (0 = not set)
    val hamanReminder: Boolean = false,    // פרשת המן, on Tuesday of the week of בשלח
    val hamanReminderMin: Int = 9 * 60,
    val shelahReminder: Boolean = false,   // תפילת השל"ה, on ערב ראש חודש סיון
    val shelahReminderMin: Int = 9 * 60,
    val levanaReminder: Boolean = false,   // קידוש לבנה, on the last nights before the end of its time
    val levanaReminderMin: Int = 20 * 60,
    val levanaFrom: Int = 3,               // from 3 or 7 days after the molad
    val specialToday: Boolean = true,      // "מה מיוחד היום" line on the home screen
    val sickNames: String = "",            // names for רפאנו and תפילה לחולה, one per line
    val resumePlace: Boolean = false,      // reopen a prayer where it was left
    val snoozeMinutes: Int = 10,           // the נודניק button on reminders
    val omerReminder: Boolean = false,
    val omerReminderMin: Int = 20 * 60,
    val tehillimReminder: Boolean = false,
    val tehillimReminderMin: Int = 20 * 60,
    // מקשים
    val volumeKeysPage: Boolean = true,    // legacy; replaced by volumeKeys
    val volumeKeys: String = "page",       // page | speed (autoscroll faster/slower) | off
    val teamimPsukei: Boolean = true,      // פסוקי דזמרא (נוסח אשכנז) and whole Bible passages with טעמי המקרא
    val quietMode: String = "off",         // during a prayer: off / vibrate / silent
    val hideInstr: Boolean = false,        // hide instructions (הנחיות)
    val readerDim: Int = 0,                // extra dimming over the prayer, percent (below the device minimum)
    val readerBrightness: Int = 0,         // screen brightness in the prayer, percent; 0 = as the device
    val tapPause: Boolean = false,         // during auto-scroll a tap pauses / resumes it
    val tapPage: Boolean = true,           // tapping the top / bottom of the prayer turns the page
    val keyScrollLines: Int = 3,           // lines per D-pad up/down press
    val digitSpeedKeys: Boolean = true,    // 1-9 = autoscroll speed, 0 = stop
    // תוכן
    val nusach: String = "edot_mizrach",   // edot_mizrach | sfard | ashkenaz
    val withMinyan: Boolean = true,
    val gender: String = "male",           // male | female: wording in ברכות השחר, מודה אני etc.
    val purimDate: String = "fourteenth",  // fourteenth | fifteenth (Shushan Purim, walled cities) | both
    val autoScroll: Boolean = false,
    val scrollSpeed: Int = 3,              // 1..10
    // מיקום
    val cityId: String = "jerusalem",      // a City id, or "gps"
    val gpsLat: Double = 31.778,
    val gpsLon: Double = 35.235,
    val gpsElevation: Double = 0.0,
    val gpsTz: String = "Asia/Jerusalem",
    // תזכורות ופתיחה אוטומטית
    val reminders: List<Reminder> = Reminder.defaults(),
    val rules: List<AutoRule> = emptyList(),
    // תפריט ראשי
    val homeOrder: List<String> = emptyList(),   // prayer ids; empty = automatic order
    val homeHidden: Set<String> = emptySet(),
    val currentFirst: Boolean = true,
    val customPrayers: List<CustomPrayer> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
)

/** A place in a prayer, by its section heading (raw label, as the engine names it). */
data class Bookmark(val id: String, val prayerId: String, val section: String, val title: String, val onHome: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("prayer", prayerId).put("section", section)
        .put("title", title).put("home", onHome)

    companion object {
        fun fromJson(o: JSONObject) = Bookmark(o.getString("id"), o.getString("prayer"), o.optString("section"),
            o.optString("title"), o.optBoolean("home"))
    }
}

/** A prayer the user typed in. "# " lines are headings, "> " lines are instructions. */
data class CustomPrayer(val id: String, val title: String, val text: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("text", text)

    companion object {
        fun fromJson(o: JSONObject) = CustomPrayer(o.getString("id"), o.optString("title"), o.optString("text"))
    }
}

data class Reminder(
    val id: String,
    val zman: String,          // a ZmanKey name
    val minutesBefore: Int,
    val enabled: Boolean,
    val days: Set<Int> = ALL_DAYS,  // 1 = Sunday … 7 = Saturday
) {
    fun toJson() = JSONObject().put("id", id).put("zman", zman).put("min", minutesBefore).put("on", enabled)
        .put("days", JSONArray(days.sorted()))

    companion object {
        val ALL_DAYS = (1..7).toSet()
        fun fromJson(o: JSONObject) = Reminder(
            o.getString("id"), o.getString("zman"), o.optInt("min", 10), o.optBoolean("on", true),
            o.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }?.ifEmpty { null } ?: ALL_DAYS,
        )
        fun defaults() = listOf(
            Reminder("r1", "SOF_SHMA_GRA", 15, false),
            Reminder("r2", "SOF_TFILA_GRA", 15, false),
            Reminder("r3", "SUNSET", 20, false),
        )
    }
}

/**
 * Open a prayer directly when the app is launched inside a time window.
 * days: 1 = Sunday … 7 = Saturday. Times are minutes after midnight; end < start wraps midnight.
 * Overrides are null when the rule keeps the regular setting.
 */
data class AutoRule(
    val id: String,
    val prayerId: String,
    val days: Set<Int>,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean = true,
    val theme: String? = null,
    val fontSize: Int? = null,
    val autoScroll: Boolean? = null,
    val section: String? = null,           // open at this heading (by name)
    val anyTime: Boolean = false,          // no hours: applies whenever this prayer is opened (an hourly rule wins)
    val brightness: Int? = null,           // percent
    val dim: Int? = null,                  // extra dimming, percent
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("prayer", prayerId).put("days", JSONArray(days.sorted()))
        .put("start", startMin).put("end", endMin).put("on", enabled)
        .put("theme", theme ?: JSONObject.NULL)
        .put("fontSize", fontSize ?: JSONObject.NULL)
        .put("auto", autoScroll ?: JSONObject.NULL)
        .put("section", section ?: JSONObject.NULL)
        .put("any", anyTime)
        .put("bright", brightness ?: JSONObject.NULL)
        .put("dim", dim ?: JSONObject.NULL)

    /** An hourly rule in its window (rules without hours never open a prayer by themselves). */
    fun matches(dayOfWeek: Int, minuteOfDay: Int): Boolean {
        if (!enabled || anyTime) return false
        return if (startMin <= endMin) {
            dayOfWeek in days && minuteOfDay in startMin until endMin
        } else {
            // wraps midnight: the part after midnight belongs to the previous day's rule
            (dayOfWeek in days && minuteOfDay >= startMin) ||
                (((dayOfWeek + 5) % 7 + 1) in days && minuteOfDay < endMin)
        }
    }

    companion object {
        /** The rule for opening [prayerId] now: an hourly rule in its window wins over one without hours. */
        fun forPrayer(rules: List<AutoRule>, prayerId: String, dayOfWeek: Int, minuteOfDay: Int): AutoRule? =
            rules.firstOrNull { it.prayerId == prayerId && it.matches(dayOfWeek, minuteOfDay) }
                ?: rules.firstOrNull { it.enabled && it.anyTime && it.prayerId == prayerId && dayOfWeek in it.days }

        fun fromJson(o: JSONObject): AutoRule {
            val d = o.optJSONArray("days") ?: JSONArray()
            return AutoRule(
                id = o.getString("id"),
                prayerId = o.getString("prayer"),
                days = (0 until d.length()).map { d.getInt(it) }.toSet(),
                startMin = o.optInt("start", 0),
                endMin = o.optInt("end", 0),
                enabled = o.optBoolean("on", true),
                theme = if (o.isNull("theme")) null else o.optString("theme"),
                fontSize = if (o.isNull("fontSize")) null else o.optInt("fontSize"),
                autoScroll = if (o.isNull("auto")) null else o.optBoolean("auto"),
                section = if (o.isNull("section")) null else o.optString("section").ifBlank { null },
                anyTime = o.optBoolean("any", false),
                brightness = if (o.isNull("bright") || !o.has("bright")) null else o.optInt("bright"),
                dim = if (o.isNull("dim") || !o.has("dim")) null else o.optInt("dim"),
            )
        }
    }
}

object Keys {
    val theme = stringPreferencesKey("theme")
    val fontSize = intPreferencesKey("fontSize")
    val fontFamily = stringPreferencesKey("fontFamily")
    val textColor = intPreferencesKey("textColor")
    val instrColor = intPreferencesKey("instrColor")
    val lineHeight = floatPreferencesKey("lineHeight")
    val align = stringPreferencesKey("align")
    val nikud = booleanPreferencesKey("nikud")
    val teamim = booleanPreferencesKey("teamim")
    val divineName = stringPreferencesKey("divineName")
    val margin = intPreferencesKey("margin")
    val keepScreenOn = booleanPreferencesKey("keepScreenOn")
    val volumeKeysPage = booleanPreferencesKey("volumeKeysPage")
    val volumeKeys = stringPreferencesKey("volumeKeys")
    val tapPage = booleanPreferencesKey("tapPage")
    val tapPause = booleanPreferencesKey("tapPause")
    val readerBrightness = intPreferencesKey("readerBrightness")
    val readerDim = intPreferencesKey("readerDim")
    val quietMode = stringPreferencesKey("quietMode")
    val hideInstr = booleanPreferencesKey("hideInstr")
    val teamimPsukei = booleanPreferencesKey("teamimPsukei")
    val fontFile = stringPreferencesKey("fontFile")
    val fullScreen = booleanPreferencesKey("fullScreen")
    val dynamicColor = booleanPreferencesKey("dynamicColor")
    val uiColor = stringPreferencesKey("uiColor")
    val clock = booleanPreferencesKey("clock")
    val statusBar = booleanPreferencesKey("statusBar")
    val alert = booleanPreferencesKey("alert")
    val purimDate = stringPreferencesKey("purimDate")
    val gender = stringPreferencesKey("gender")
    val alertMinutes = intPreferencesKey("alertMinutes")
    val introSeen = booleanPreferencesKey("introSeen")
    val seenVersion = intPreferencesKey("seenVersion")
    val alertSeconds = intPreferencesKey("alertSeconds")
    val alertAll = booleanPreferencesKey("alertAll")
    val alertPrayers = stringPreferencesKey("alertPrayers")
    val alertAuto = booleanPreferencesKey("alertAuto")
    val tehillimMode = stringPreferencesKey("tehillimMode")
    val tehillimPerDay = intPreferencesKey("tehillimPerDay")
    val tehillimStart = longPreferencesKey("tehillimStart")
    val tehillimDays = stringPreferencesKey("tehillimDays")
    val tehillimYomTov = booleanPreferencesKey("tehillimYomTov")
    val tehillimReminder = booleanPreferencesKey("tehillimReminder")
    val omerReminder = booleanPreferencesKey("omerReminder")
    val hamanReminder = booleanPreferencesKey("hamanReminder")
    val hamanReminderMin = intPreferencesKey("hamanReminderMin")
    val shelahReminder = booleanPreferencesKey("shelahReminder")
    val shelahReminderMin = intPreferencesKey("shelahReminderMin")
    val levanaReminder = booleanPreferencesKey("levanaReminder")
    val levanaReminderMin = intPreferencesKey("levanaReminderMin")
    val levanaFrom = intPreferencesKey("levanaFrom")
    val specialToday = booleanPreferencesKey("specialToday")
    val sickNames = stringPreferencesKey("sickNames")
    val resumePlace = booleanPreferencesKey("resumePlace")
    val snoozeMinutes = intPreferencesKey("snoozeMinutes")
    val omerReminderMin = intPreferencesKey("omerReminderMin")
    val tehillimReminderMin = intPreferencesKey("tehillimReminderMin")
    val reminderSound = stringPreferencesKey("reminderSound")
    val keyScrollLines = intPreferencesKey("keyScrollLines")
    val digitSpeedKeys = booleanPreferencesKey("digitSpeedKeys")
    val homeOrder = stringPreferencesKey("homeOrder")
    val homeHidden = stringPreferencesKey("homeHidden")
    val currentFirst = booleanPreferencesKey("currentFirst")
    val customPrayers = stringPreferencesKey("customPrayers")
    val bookmarks = stringPreferencesKey("bookmarks")
    val nusach = stringPreferencesKey("nusach")
    val withMinyan = booleanPreferencesKey("withMinyan")
    val autoScroll = booleanPreferencesKey("autoScroll")
    val scrollSpeed = intPreferencesKey("scrollSpeed")
    val cityId = stringPreferencesKey("cityId")
    val gpsLat = doublePreferencesKey("gpsLat")
    val gpsLon = doublePreferencesKey("gpsLon")
    val gpsElevation = doublePreferencesKey("gpsElevation")
    val gpsTz = stringPreferencesKey("gpsTz")
    val reminders = stringPreferencesKey("reminders")
    val rules = stringPreferencesKey("rules")
}

private fun Preferences.toSettings(): AppSettings {
    val d = AppSettings()
    return AppSettings(
        theme = this[Keys.theme] ?: d.theme,
        fontSize = this[Keys.fontSize] ?: d.fontSize,
        fontFamily = this[Keys.fontFamily] ?: d.fontFamily,
        textColor = this[Keys.textColor] ?: d.textColor,
        instrColor = this[Keys.instrColor] ?: d.instrColor,
        lineHeight = this[Keys.lineHeight] ?: d.lineHeight,
        align = this[Keys.align] ?: d.align,
        nikud = this[Keys.nikud] ?: d.nikud,
        teamim = this[Keys.teamim] ?: d.teamim,
        divineName = this[Keys.divineName] ?: d.divineName,
        margin = this[Keys.margin] ?: d.margin,
        keepScreenOn = this[Keys.keepScreenOn] ?: d.keepScreenOn,
        volumeKeysPage = this[Keys.volumeKeysPage] ?: d.volumeKeysPage,
        volumeKeys = this[Keys.volumeKeys] ?: if (this[Keys.volumeKeysPage] == false) "off" else d.volumeKeys,
        tapPage = this[Keys.tapPage] ?: d.tapPage,
        tapPause = this[Keys.tapPause] ?: d.tapPause,
        readerBrightness = this[Keys.readerBrightness] ?: d.readerBrightness,
        readerDim = this[Keys.readerDim] ?: d.readerDim,
        quietMode = this[Keys.quietMode] ?: d.quietMode,
        hideInstr = this[Keys.hideInstr] ?: d.hideInstr,
        teamimPsukei = this[Keys.teamimPsukei] ?: d.teamimPsukei,
        fontFile = this[Keys.fontFile] ?: d.fontFile,
        fullScreen = this[Keys.fullScreen] ?: d.fullScreen,
        dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
        uiColor = this[Keys.uiColor] ?: if (this[Keys.dynamicColor] == true) "system" else d.uiColor,
        clock = this[Keys.clock] ?: d.clock,
        statusBar = this[Keys.statusBar] ?: d.statusBar,
        alert = this[Keys.alert] ?: d.alert,
        purimDate = this[Keys.purimDate] ?: d.purimDate,
        gender = this[Keys.gender] ?: d.gender,
        alertMinutes = this[Keys.alertMinutes] ?: d.alertMinutes,
        introSeen = this[Keys.introSeen] ?: d.introSeen,
        seenVersion = this[Keys.seenVersion] ?: d.seenVersion,
        alertSeconds = this[Keys.alertSeconds] ?: d.alertSeconds,
        alertAll = this[Keys.alertAll] ?: d.alertAll,
        alertPrayers = this[Keys.alertPrayers]?.let { strList(it).toSet() } ?: d.alertPrayers,
        alertAuto = this[Keys.alertAuto] ?: d.alertAuto,
        tehillimMode = this[Keys.tehillimMode] ?: d.tehillimMode,
        tehillimPerDay = this[Keys.tehillimPerDay] ?: d.tehillimPerDay,
        tehillimStart = this[Keys.tehillimStart] ?: d.tehillimStart,
        tehillimDays = this[Keys.tehillimDays]?.let { strList(it).mapNotNull { x -> x.toIntOrNull() }.toSet() } ?: d.tehillimDays,
        tehillimYomTov = this[Keys.tehillimYomTov] ?: d.tehillimYomTov,
        tehillimReminder = this[Keys.tehillimReminder] ?: d.tehillimReminder,
        omerReminder = this[Keys.omerReminder] ?: d.omerReminder,
        hamanReminder = this[Keys.hamanReminder] ?: d.hamanReminder,
        hamanReminderMin = this[Keys.hamanReminderMin] ?: d.hamanReminderMin,
        shelahReminder = this[Keys.shelahReminder] ?: d.shelahReminder,
        shelahReminderMin = this[Keys.shelahReminderMin] ?: d.shelahReminderMin,
        levanaReminder = this[Keys.levanaReminder] ?: d.levanaReminder,
        levanaReminderMin = this[Keys.levanaReminderMin] ?: d.levanaReminderMin,
        levanaFrom = this[Keys.levanaFrom] ?: d.levanaFrom,
        specialToday = this[Keys.specialToday] ?: d.specialToday,
        sickNames = this[Keys.sickNames] ?: d.sickNames,
        resumePlace = this[Keys.resumePlace] ?: d.resumePlace,
        snoozeMinutes = this[Keys.snoozeMinutes] ?: d.snoozeMinutes,
        omerReminderMin = this[Keys.omerReminderMin] ?: d.omerReminderMin,
        tehillimReminderMin = this[Keys.tehillimReminderMin] ?: d.tehillimReminderMin,
        reminderSound = this[Keys.reminderSound] ?: d.reminderSound,
        keyScrollLines = this[Keys.keyScrollLines] ?: d.keyScrollLines,
        digitSpeedKeys = this[Keys.digitSpeedKeys] ?: d.digitSpeedKeys,
        homeOrder = this[Keys.homeOrder]?.let { strList(it) } ?: d.homeOrder,
        homeHidden = this[Keys.homeHidden]?.let { strList(it).toSet() } ?: d.homeHidden,
        currentFirst = this[Keys.currentFirst] ?: d.currentFirst,
        customPrayers = this[Keys.customPrayers]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { CustomPrayer.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.customPrayers,
        bookmarks = this[Keys.bookmarks]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { Bookmark.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.bookmarks,
        nusach = this[Keys.nusach] ?: d.nusach,
        withMinyan = this[Keys.withMinyan] ?: d.withMinyan,
        autoScroll = this[Keys.autoScroll] ?: d.autoScroll,
        scrollSpeed = this[Keys.scrollSpeed] ?: d.scrollSpeed,
        cityId = this[Keys.cityId] ?: d.cityId,
        gpsLat = this[Keys.gpsLat] ?: d.gpsLat,
        gpsLon = this[Keys.gpsLon] ?: d.gpsLon,
        gpsElevation = this[Keys.gpsElevation] ?: d.gpsElevation,
        gpsTz = this[Keys.gpsTz] ?: d.gpsTz,
        reminders = this[Keys.reminders]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { Reminder.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.reminders,
        rules = this[Keys.rules]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { AutoRule.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.rules,
    )
}

private fun strList(s: String): List<String> =
    runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())

class SettingsRepo(private val context: Context) {
    val flow: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun get(): AppSettings = flow.first()

    /** For broadcast receivers and widgets that cannot suspend comfortably. */
    fun getBlocking(): AppSettings = runBlocking { get() }

    suspend fun update(block: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = block(p.toSettings())
            p[Keys.theme] = s.theme
            p[Keys.fontSize] = s.fontSize
            p[Keys.fontFamily] = s.fontFamily
            p[Keys.textColor] = s.textColor
            p[Keys.instrColor] = s.instrColor
            p[Keys.lineHeight] = s.lineHeight
            p[Keys.align] = s.align
            p[Keys.nikud] = s.nikud
            p[Keys.teamim] = s.teamim
            p[Keys.divineName] = s.divineName
            p[Keys.margin] = s.margin
            p[Keys.keepScreenOn] = s.keepScreenOn
            p[Keys.volumeKeysPage] = s.volumeKeysPage
            p[Keys.volumeKeys] = s.volumeKeys
            p[Keys.tapPage] = s.tapPage
            p[Keys.tapPause] = s.tapPause
            p[Keys.readerBrightness] = s.readerBrightness
            p[Keys.readerDim] = s.readerDim
            p[Keys.quietMode] = s.quietMode
            p[Keys.hideInstr] = s.hideInstr
            p[Keys.teamimPsukei] = s.teamimPsukei
            p[Keys.fontFile] = s.fontFile
            p[Keys.fullScreen] = s.fullScreen
            p[Keys.dynamicColor] = s.dynamicColor
            p[Keys.uiColor] = s.uiColor
            p[Keys.clock] = s.clock
            p[Keys.statusBar] = s.statusBar
            p[Keys.alert] = s.alert
            p[Keys.purimDate] = s.purimDate
            p[Keys.gender] = s.gender
            p[Keys.alertMinutes] = s.alertMinutes
            p[Keys.introSeen] = s.introSeen
            p[Keys.seenVersion] = s.seenVersion
            p[Keys.alertSeconds] = s.alertSeconds
            p[Keys.alertAll] = s.alertAll
            p[Keys.alertPrayers] = JSONArray(s.alertPrayers.toList()).toString()
            p[Keys.alertAuto] = s.alertAuto
            p[Keys.tehillimMode] = s.tehillimMode
            p[Keys.tehillimPerDay] = s.tehillimPerDay
            p[Keys.tehillimStart] = s.tehillimStart
            p[Keys.tehillimDays] = JSONArray(s.tehillimDays.sorted().map { it.toString() }).toString()
            p[Keys.tehillimYomTov] = s.tehillimYomTov
            p[Keys.tehillimReminder] = s.tehillimReminder
            p[Keys.omerReminder] = s.omerReminder
            p[Keys.hamanReminder] = s.hamanReminder
            p[Keys.hamanReminderMin] = s.hamanReminderMin
            p[Keys.shelahReminder] = s.shelahReminder
            p[Keys.shelahReminderMin] = s.shelahReminderMin
            p[Keys.levanaReminder] = s.levanaReminder
            p[Keys.levanaReminderMin] = s.levanaReminderMin
            p[Keys.levanaFrom] = s.levanaFrom
            p[Keys.specialToday] = s.specialToday
            p[Keys.sickNames] = s.sickNames
            p[Keys.resumePlace] = s.resumePlace
            p[Keys.snoozeMinutes] = s.snoozeMinutes
            p[Keys.omerReminderMin] = s.omerReminderMin
            p[Keys.tehillimReminderMin] = s.tehillimReminderMin
            p[Keys.reminderSound] = s.reminderSound
            p[Keys.keyScrollLines] = s.keyScrollLines
            p[Keys.digitSpeedKeys] = s.digitSpeedKeys
            p[Keys.homeOrder] = JSONArray(s.homeOrder).toString()
            p[Keys.homeHidden] = JSONArray(s.homeHidden.toList()).toString()
            p[Keys.currentFirst] = s.currentFirst
            p[Keys.customPrayers] = JSONArray(s.customPrayers.map { it.toJson() }).toString()
            p[Keys.bookmarks] = JSONArray(s.bookmarks.map { it.toJson() }).toString()
            p[Keys.nusach] = s.nusach
            p[Keys.withMinyan] = s.withMinyan
            p[Keys.autoScroll] = s.autoScroll
            p[Keys.scrollSpeed] = s.scrollSpeed
            p[Keys.cityId] = s.cityId
            p[Keys.gpsLat] = s.gpsLat
            p[Keys.gpsLon] = s.gpsLon
            p[Keys.gpsElevation] = s.gpsElevation
            p[Keys.gpsTz] = s.gpsTz
            p[Keys.reminders] = JSONArray(s.reminders.map { it.toJson() }).toString()
            p[Keys.rules] = JSONArray(s.rules.map { it.toJson() }).toString()
        }
    }
}

/** Whether שמירת ערנות runs in this prayer. */
fun AppSettings.alertFor(prayerId: String): Boolean = alert && (alertAll || prayerId in alertPrayers)

/** The toolbar switch: turns שמירת ערנות on or off for one prayer, keeping the others as they were. */
fun AppSettings.toggleAlertFor(prayerId: String, allIds: List<String>): AppSettings =
    if (alertFor(prayerId)) {
        if (alertAll) copy(alertAll = false, alertPrayers = allIds.toSet() - prayerId) else copy(alertPrayers = alertPrayers - prayerId)
    } else {
        if (!alert) copy(alert = true, alertAll = false, alertPrayers = setOf(prayerId)) else copy(alertPrayers = alertPrayers + prayerId)
    }

/**
 * Settings backup: every stored preference with its type, as JSON. Restoring writes the stored
 * values back over the current ones (anything the backup does not have stays as it is).
 */
object SettingsBackup {
    private val SKIP = setOf("seenVersion", "introSeen")

    fun toJson(p: Preferences): String {
        val m = JSONObject()
        p.asMap().forEach { (k, v) ->
            if (k.name in SKIP) return@forEach
            val (t, value) = when (v) {
                is Boolean -> "b" to v
                is Int -> "i" to v
                is Long -> "l" to v
                is Float -> "f" to v.toDouble()
                is Double -> "d" to v
                is String -> "s" to v
                is Set<*> -> "ss" to JSONArray(v.map { it.toString() })
                else -> return@forEach
            }
            m.put(k.name, JSONObject().put("t", t).put("v", value))
        }
        return JSONObject().put("app", "imrei-pi").put("format", 1).put("prefs", m).toString(1)
    }

    /** Throws if the text is not a backup of this app. */
    fun apply(json: String, p: androidx.datastore.preferences.core.MutablePreferences) {
        val o = JSONObject(json)
        require(o.optString("app") == "imrei-pi") { "not a backup of this app" }
        val m = o.getJSONObject("prefs")
        for (name in m.keys()) {
            if (name in SKIP) continue
            val e = m.getJSONObject(name)
            when (e.getString("t")) {
                "b" -> p[booleanPreferencesKey(name)] = e.getBoolean("v")
                "i" -> p[intPreferencesKey(name)] = e.getInt("v")
                "l" -> p[longPreferencesKey(name)] = e.getLong("v")
                "f" -> p[floatPreferencesKey(name)] = e.getDouble("v").toFloat()
                "d" -> p[doublePreferencesKey(name)] = e.getDouble("v")
                "s" -> p[stringPreferencesKey(name)] = e.getString("v")
                "ss" -> e.getJSONArray("v").let { a ->
                    p[androidx.datastore.preferences.core.stringSetPreferencesKey(name)] = (0 until a.length()).map { a.getString(it) }.toSet()
                }
            }
        }
    }

    suspend fun export(context: Context): String = toJson(context.dataStore.data.first())

    suspend fun restore(context: Context, json: String) {
        context.dataStore.edit { apply(json, it) }
    }
}
