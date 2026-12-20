package com.siduri.lite

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One Activity, one WebView: the home screen, settings, zmanim and the reader are all
 * in assets/lite/index.html. Native code keeps the settings, computes the day (KosherJava)
 * and forwards the volume and back keys.
 */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pageReady = false

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            // fonts and data chunks are loaded from file:///android_asset
            settings.allowFileAccessFromFileURLs = true
            settings.allowUniversalAccessFromFileURLs = true
            settings.textZoom = 100
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            isVerticalScrollBarEnabled = true
            addJavascriptInterface(Native(this@MainActivity), "LiteNative")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                // the page never navigates away
                @Deprecated("API 19")
                override fun shouldOverrideUrlLoading(view: WebView, url: String) = true
                override fun onPageFinished(view: WebView, url: String) { pageReady = true }
            }
            loadUrl("file:///android_asset/lite/index.html")
        }
        setContentView(web)
    }

    override fun onResume() {
        super.onResume()
        if (pageReady) js("LiteApp.onResume()")
    }

    fun js(code: String) = web.evaluateJavascript(code, null)

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> { js("LiteApp.key('down')"); return true }
            KeyEvent.KEYCODE_VOLUME_UP -> { js("LiteApp.key('up')"); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { js("LiteApp.key('down')"); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { js("LiteApp.key('up')"); return true }
            KeyEvent.KEYCODE_MENU -> { js("LiteApp.key('menu')"); return true }
            KeyEvent.KEYCODE_BACK -> { js("LiteApp.back()"); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) true else super.onKeyUp(keyCode, event)

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}

/** Called from the page (on a WebView thread). */
class Native(private val activity: MainActivity) {
    private val prefs = activity.getSharedPreferences("lite", Context.MODE_PRIVATE)

    @JavascriptInterface fun getSettings(): String = prefs.getString("settings", "{}") ?: "{}"

    @JavascriptInterface fun setSettings(json: String) { prefs.edit().putString("settings", json).apply() }

    private fun settings(): JSONObject = runCatching { JSONObject(getSettings()) }.getOrDefault(JSONObject())

    private fun place(): Place = Place.of(settings().optString("city", "jerusalem"))

    @JavascriptInterface fun day(): String = runCatching {
        val s = settings()
        DayModel(place(), Date(), s.optString("nusach", "edot_mizrach"), s.optString("purimDate", "fourteenth")).toJson().toString()
    }.getOrElse { JSONObject().put("error", it.toString()).toString() }

    @JavascriptInterface fun zmanim(): String = runCatching {
        val p = place()
        val day = Ymd.of(Date(), p.zone)
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = p.zone }
        val list = JSONArray()
        Cal.zmanim(day, p).forEach { (label, t) -> list.put(JSONObject().put("label", label).put("time", fmt.format(t))) }
        JSONObject().put("place", p.name).put("hebrewDate", Cal.hebrewDate(day, p.israel)).put("date", day.toString())
            .put("list", list).toString()
    }.getOrElse { JSONObject().put("error", it.toString()).toString() }

    @JavascriptInterface fun cities(): String {
        val a = JSONArray()
        Cities.all.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("israel", it.israel)) }
        return a.toString()
    }

    @JavascriptInterface fun keepScreenOn(on: Boolean) {
        activity.runOnUiThread {
            if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @JavascriptInterface fun fullscreen(on: Boolean) {
        activity.runOnUiThread {
            if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    @JavascriptInterface fun exit() { activity.runOnUiThread { activity.finish() } }

    @JavascriptInterface fun version(): String = BuildConfig.VERSION_NAME
}
