package com.siduri.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.Tehillim
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Colors the reader page uses, as CSS strings. */
data class ReaderColors(val bg: Int, val text: Int, val instr: Int, val accent: Int, val dark: Boolean)

fun readerColors(s: AppSettings, dark: Boolean): ReaderColors {
    val base = if (dark) {
        ReaderColors(Color.BLACK, 0xFFE8E6E3.toInt(), 0xFFB3A48A.toInt(), 0xFFE0B050.toInt(), true)
    } else {
        ReaderColors(0xFFFFFDF8.toInt(), 0xFF1B1B1B.toInt(), 0xFF6B5B3E.toInt(), 0xFF8A5A00.toInt(), false)
    }
    // a color chosen for one theme can be unreadable in the other (white text on the light page):
    // a custom color is used only where it stands out from the background
    fun pick(custom: Int, fallback: Int) = if (custom != 0 && contrast(custom, base.bg) >= 3.0) custom else fallback
    return base.copy(text = pick(s.textColor, base.text), instr = pick(s.instrColor, base.instr))
}

private fun luminance(c: Int): Double {
    fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
    return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
}

/** WCAG contrast ratio, 1 to 21. */
fun contrast(a: Int, b: Int): Double {
    val la = luminance(a); val lb = luminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun Int.css(): String = String.format("#%06X", 0xFFFFFF and this)
private fun Int.cssAlpha(a: Double): String =
    "rgba(${Color.red(this)},${Color.green(this)},${Color.blue(this)},$a)"

fun displayJson(s: AppSettings, c: ReaderColors): JSONObject = JSONObject()
    .put("divineName", s.divineName)
    .put("nikud", s.nikud)
    .put("teamim", s.teamim)
    .put("align", s.align)
    .put("fontSize", s.fontSize)
    .put("lineHeight", s.lineHeight.toDouble())
    .put("fontFamily", s.fontFamily)
    .put("fontUrl", if (s.fontFile.isNotBlank()) devFontUrl(s.fontFile) else "")
    .put("margin", s.margin)
    .put("speed", s.scrollSpeed)
    .put("tapPage", s.tapPage)
    .put("tapPause", s.tapPause)
    .put("hideInstr", s.hideInstr)
    .put(
        "colors", JSONObject()
            .put("bg", c.bg.css()).put("text", c.text.css()).put("instr", c.instr.css())
            .put("accent", c.accent.css()).put("subtle", c.accent.cssAlpha(0.14)).put("dark", c.dark),
    )

const val DEVFONT_PREFIX = "https://appassets.androidplatform.net/devfont/"
private const val B64 = android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING

/** The file path travels base64-encoded so no slashes reach the URL path. */
fun devFontUrl(path: String): String =
    DEVFONT_PREFIX + android.util.Base64.encodeToString(path.toByteArray(), B64) + "." + path.substringAfterLast('.', "ttf")

fun openJson(s: AppSettings, c: ReaderColors, prayer: Prayer, date: LocalDate, israel: Boolean, autoscroll: Boolean, section: String? = null, resume: Double = 0.0): JSONObject {
    val o = JSONObject()
        .put("nusach", s.nusach)
        .put("withMinyan", s.withMinyan)
        .put("purimDate", s.purimDate)
        .put("gender", s.gender)
        .put("teamimPsukei", s.teamimPsukei)
        .put("isInIsrael", israel)
        .put("date", date.toString())
        .put("autoscroll", autoscroll)
        .put("display", displayJson(s, c))
    if (!section.isNullOrBlank()) o.put("section", section)
    if (resume > 0) o.put("resume", resume)
    if (prayer.isService) {
        val season = com.siduri.app.prayer.SpecialToday.season(date, israel)
        if (season.isNotEmpty()) o.put("season", JSONObject(season as Map<*, *>))
    }
    val names = s.sickNames.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (names.isNotEmpty()) o.put("names", JSONArray(names))
    when {
        prayer.isService -> o.put("service", prayer.engineId)
        prayer.isTehillim -> Tehillim.titleAndText(prayer.id, s, date, israel).let { (t, text) ->
            o.put("custom", JSONObject().put("title", t).put("text", text))
        }
        prayer.isText -> runCatching {
            com.siduri.app.SiduriApp.instance.assets.open("texts/${prayer.engineId}.txt").bufferedReader().use { it.readText() }
        }.getOrNull()?.let { o.put("custom", JSONObject().put("title", prayer.title).put("text", it)) }
        prayer.isCustom -> s.customPrayers.firstOrNull { it.id == prayer.engineId }?.let {
            o.put("custom", JSONObject().put("title", it.title).put("text", it.text))
        }
        else -> o.put("extra", prayer.engineId)
    }
    return o
}

data class NavItem(val label: String, val anchor: String)

/** Receives calls from reader.js (on a WebView thread) and forwards them to the main thread. */
class ReaderBridge(private val listener: () -> Listener?) {
    interface Listener {
        fun onReady()
        fun onLoaded(title: String, nav: List<NavItem>)
        fun onError(message: String)
        fun onTapCenter()
        fun onAutoscroll(on: Boolean)
        fun onSection(anchor: String, label: String) {}
        fun onNav(reqId: Int, items: List<Pair<String, String>>) {}
        fun onActivity() {}
        fun onFontSize(size: Int) {}
        fun onPosition(ratio: Double) {}
        fun onSectionRaw(label: String) {}
    }

    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface fun onReady() { main.post { listener()?.onReady() } }

    @JavascriptInterface fun onLoaded(title: String, navJson: String) {
        val nav = runCatching {
            val a = JSONArray(navJson)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> NavItem(o.getString("label"), o.getString("anchor")) } }
        }.getOrDefault(emptyList())
        main.post { listener()?.onLoaded(title, nav) }
    }

    @JavascriptInterface fun onError(message: String) { main.post { listener()?.onError(message) } }
    @JavascriptInterface fun onTapCenter() { main.post { listener()?.onTapCenter() } }
    @JavascriptInterface fun onAutoscroll(on: Boolean) { main.post { listener()?.onAutoscroll(on) } }
    @JavascriptInterface fun onSection(anchor: String, label: String) { main.post { listener()?.onSection(anchor, label) } }
    @JavascriptInterface fun onActivity() { main.post { listener()?.onActivity() } }
    @JavascriptInterface fun onFontSize(size: Int) { main.post { listener()?.onFontSize(size) } }
    @JavascriptInterface fun onPosition(ratio: Double) { main.post { listener()?.onPosition(ratio) } }
    @JavascriptInterface fun onSectionRaw(label: String) { main.post { listener()?.onSectionRaw(label) } }
    @JavascriptInterface fun onNav(reqId: Int, json: String) {
        val items = runCatching {
            val a = JSONArray(json)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("label") to o.optString("shown", o.getString("label")) } }
        }.getOrDefault(emptyList())
        main.post { listener()?.onNav(reqId, items) }
    }
}

/**
 * One WebView for the whole app, created at start-up so the engine is already
 * loaded when the user picks a prayer.
 */
class ReaderWeb(context: Context) {
    var listener: ReaderBridge.Listener? = null
    var ready = false
        private set
    private val pending = mutableListOf<String>()

    // onReady from the page flushes anything queued before it loaded, then forwards.
    private val relay = object : ReaderBridge.Listener {
        override fun onReady() { markReady(); listener?.onReady() }
        override fun onLoaded(title: String, nav: List<NavItem>) { listener?.onLoaded(title, nav) }
        override fun onError(message: String) { listener?.onError(message) }
        override fun onTapCenter() { listener?.onTapCenter() }
        override fun onAutoscroll(on: Boolean) { listener?.onAutoscroll(on) }
        override fun onSection(anchor: String, label: String) { listener?.onSection(anchor, label) }
        override fun onNav(reqId: Int, items: List<Pair<String, String>>) { navCallbacks.remove(reqId)?.invoke(items) }
        override fun onActivity() { listener?.onActivity() }
        override fun onFontSize(size: Int) { listener?.onFontSize(size) }
        override fun onPosition(ratio: Double) { listener?.onPosition(ratio) }
        override fun onSectionRaw(label: String) { listener?.onSectionRaw(label) }
    }
    private val navCallbacks = mutableMapOf<Int, (List<Pair<String, String>>) -> Unit>()
    private var navSeq = 0

    /** Section labels (raw, shown) of a prayer, without displaying it. */
    fun navFor(params: JSONObject, cb: (List<Pair<String, String>>) -> Unit) {
        val id = ++navSeq
        navCallbacks[id] = cb
        js("SiduriReader.navFor($id, ${JSONObject.quote(params.toString())})")
    }

    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(context.applicationContext).apply {
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context.applicationContext))
            .addPathHandler("/devfont/", DeviceFontHandler(context.applicationContext))
            .build()
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.textZoom = 100
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        isVerticalScrollBarEnabled = true
        scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        overScrollMode = View.OVER_SCROLL_NEVER
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        addJavascriptInterface(ReaderBridge { relay }, "SiduriHost")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        loadUrl("https://appassets.androidplatform.net/assets/siddur/reader.html")
    }
    private fun markReady() {
        ready = true
        pending.forEach { view.evaluateJavascript(it, null) }
        pending.clear()
    }

    fun js(code: String) {
        if (ready) view.evaluateJavascript(code, null) else pending += code
    }

    fun open(params: JSONObject) {
        pending.removeAll { it.startsWith("SiduriReader.open(") }
        js("SiduriReader.open(${JSONObject.quote(params.toString())})")
    }

    fun setDisplay(d: JSONObject) = js("SiduriReader.setDisplay(${JSONObject.quote(d.toString())})")
    fun page(dir: Int) = js("SiduriReader.page($dir)")
    fun scrollBy(px: Int) = js("SiduriReader.scrollBy($px)")
    fun jump(anchor: String) = js("SiduriReader.jump(${JSONObject.quote(anchor)})")
    fun jumpLabel(label: String) = js("SiduriReader.jumpLabel(${JSONObject.quote(label)})")
    fun autoscroll(on: Boolean) = js("SiduriReader.autoscroll($on)")
    fun toggleAutoscroll() = js("SiduriReader.toggleAutoscroll()")
    fun hold(on: Boolean) = js("SiduriReader.hold($on)")
    fun setSpeed(level: Int) = js("SiduriReader.setSpeed($level)")
    fun scrollLines(n: Int) = js("SiduriReader.scrollLines($n)")
    fun heading(dir: Int) = js("SiduriReader.heading($dir)")
    fun showSample(html: String) = js("SiduriReader.showSample(${JSONObject.quote(html)})")

    fun detach() { (view.parent as? ViewGroup)?.removeView(view) }
}

/**
 * Serves a font file chosen by the user: one imported into the app's files, or a
 * system font. Nothing outside those two folders is served.
 */
class DeviceFontHandler(private val context: Context) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val encoded = path.substringAfterLast('/').substringBeforeLast('.')
        val decoded = runCatching { String(android.util.Base64.decode(encoded, B64)) }.getOrNull() ?: return null
        val f = java.io.File(decoded).canonicalFile
        val allowed = listOf(java.io.File(context.filesDir, "fonts").canonicalPath, "/system/fonts", "/product/fonts")
        if (allowed.none { f.path.startsWith("$it/") } || !f.isFile) return null
        val mime = if (f.name.endsWith(".otf", true)) "font/otf" else "font/ttf"
        return WebResourceResponse(mime, null, f.inputStream())
    }
}

/** Sample text for the settings preview: heading, instruction, prayer lines with nikud and te'amim. */
const val SAMPLE_HTML = """<h3 class="s-section" id="p0">ברכות השחר</h3>
<div class="s-instruction"><div class="s-line">כשקם ממיטתו יאמר:</div></div>
<div class="s-seg"><div class="s-line"><span class="s-firstword">בָּרוּךְ</span> אַתָּה יְהֹוָה אֱלֹהֵינוּ מֶלֶךְ הָעוֹלָם, אֲשֶׁר נָתַן לַשֶּׂכְוִי בִינָה לְהַבְחִין בֵּין יוֹם וּבֵין לָיְלָה.</div></div>
<div class="s-seg"><div class="s-line"><span class="s-firstword">שְׁמַ֖ע</span> יִשְׂרָאֵ֑ל יְהֹוָ֥ה אֱלֹהֵ֖ינוּ יְהֹוָ֥ה ׀ אֶחָֽד׃</div></div>"""
