package com.siduri.app.reminders

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The day's count of the Omer in the user's nusach ("הַיּוֹם … בָּעֹמֶר / לָעֹמֶר"), from the engine's own data. */
object Omer {
    @Volatile private var days: JSONArray? = null

    private fun load(context: Context): JSONArray? {
        days?.let { return it }
        val raw = runCatching { context.assets.open("siddur/data/chunks/omer.js").bufferedReader().readText() }.getOrNull() ?: return null
        val found = parse(raw)
        days = found
        return found
    }

    internal fun parse(raw: String): JSONArray? {
        val start = raw.indexOf('{', raw.indexOf("register("))
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { find(JSONObject(raw.substring(start, end + 1))) }.getOrNull()
    }

    private fun find(o: JSONObject): JSONArray? {
        o.optJSONObject("omer_mapping")?.optJSONArray("days")?.let { return it }
        for (k in o.keys()) { o.optJSONObject(k)?.let { c -> find(c)?.let { return it } } }
        return null
    }

    /** The text for [day] (1–49); "ספירת העומר: יום N" if the data is missing. */
    fun text(context: Context, day: Int, nusach: String): String {
        val d = load(context)?.optJSONObject(day - 1)
        val t = d?.optString("text_$nusach")?.ifBlank { null }
            ?: d?.optString("text_edot_mizrach")?.ifBlank { null }
        return t?.trim()?.trimEnd(':') ?: "ספירת העומר: יום $day"
    }
}
