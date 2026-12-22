package com.siduri.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.siduri.app.Catalog
import com.siduri.app.MainActivity
import com.siduri.app.Siddur
import com.siduri.app.Today
import com.siduri.app.engine.Glide
import com.siduri.app.engine.Item
import com.siduri.app.engine.Sections
import com.siduri.app.engine.Teamim
import com.siduri.app.prayer.AlertClock
import kotlin.concurrent.thread

/**
 * A prayer. The text is a list of short items, so only what is on the screen is laid out,
 * which keeps even שחרית of a Yom Tov quick on a slow phone.
 *
 * Keys: ▲▼ scroll, 2/8 a page, 4/6 (◀▶) the previous or next section, 5 or OK the list of
 * sections, * and # the size of the letters, 0 automatic scrolling, 1 the beginning,
 * menu: the sections too (on a touch screen, by the settings, with auto scroll). Back leaves the prayer.
 */
class ReaderPage(act: MainActivity, private val id: String, private val section: String?) : Page(act) {
    override val inPlace get() = false
    private var opened: Catalog.Opened? = null
    private var error: String? = null
    private var loading = false
    private lateinit var list: ListView
    private lateinit var titleView: TextView
    private lateinit var sectionView: TextView
    private lateinit var progress: ProgressLine
    private lateinit var keysBar: View
    private lateinit var topBox: LinearLayout
    /** Height of the top bar, without the line of progress under it. */
    private var barH = 0
    private var barShown = true
    /** Until when a movement is not the user's scrolling (a jump, another size). */
    private var still = 0L
    private var seen = 0 to 0
    private var special: TextView? = null
    private val main = Handler(Looper.getMainLooper())
    private var size: Int = p.fontSize
    private var auto = false
    private var speed: Int = p.scrollSpeed
    private var restored = false
    private var lastSection = -1
    private var adapter: Adapter? = null
    /** Where the list was when the page is built again (new settings): first position and its top. */
    private var keep: Pair<Int, Int>? = null

    /** The settings [opened] was made with: first those that change the text, then its writing. */
    private var contentKey: Pair<String, String>? = null
    private fun content() = "${p.nusach} ${p.female} ${p.withMinyan} ${p.purimDate} ${p.cityId}" to "${p.divineName} ${p.teamim} ${p.sickOn} ${p.sickNames}"

    private val dayKey: String = act.day().let { (if (id == Siddur.MAARIV) it.night else it.day).toString() }

    // ---------- building ----------

    override fun build(): View {
        val t = ui.t
        if (::list.isInitialized && opened != null) keep = topPos()
        size = p.fontSize
        speed = p.scrollSpeed
        special = null
        lastSection = -1
        // another setting changed what is said or how it is written: made again
        if (opened != null && contentKey != content()) {
            if (contentKey?.first != content().first) { keep = null; restored = true }
            opened = null
        }
        val frame = ui.vertical().apply { setBackgroundColor(t.readerBg) }
        val bar = ui.horizontal().apply {
            setBackgroundColor(t.surface)
            setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5))
        }
        titleView = ui.text(opened?.title ?: "", ui.bodySp + 1, t.text, bold = true, lines = 1)
        sectionView = ui.text("", ui.subSp + 0.5f, t.sub, lines = 1).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(sectionView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // a touch screen has no menu key
        if (Device.touch(act)) bar.addView(ui.iconButton(if (Device.prayerMenu(act, p) == "menu") "תפריט" else "קטעים", "קטעים ותפריט", "reader:menu") { menu() }.apply {
            isFocusable = false; setTextSize(TypedValue.COMPLEX_UNIT_SP, ui.subSp + 1); setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4))
        },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = ui.dp(6) })
        // the bar lies over the list, so hiding it does not move the text; the line of progress stays
        topBox = ui.vertical().apply { addView(bar) }
        progress = ProgressLine(act, t.line, t.readerAccent)
        topBox.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(3)))
        topBox.measure(View.MeasureSpec.makeMeasureSpec(act.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        barH = topBox.measuredHeight - ui.dp(3)
        barShown = true

        list = ListView(act).apply {
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = true
            setBackgroundColor(t.readerBg)
            cacheColorHint = t.readerBg
            selector = android.graphics.drawable.ColorDrawable(0)
            itemsCanFocus = false
            isFocusable = true
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            tag = "reader"
            // room after the end, so the last sections can also come to the top of the screen
            setPadding(ui.dp(12), barH + ui.dp(3) + ui.dp(4), ui.dp(12), (act.resources.displayMetrics.heightPixels * 0.55f).toInt())
            clipToPadding = false
        }
        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(v: AbsListView?, s: Int) {}
            override fun onScroll(v: AbsListView?, first: Int, visible: Int, total: Int) { follow(); onScrolled() }
        })
        touch()
        frame.addView(FrameLayout(act).apply {
            addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(topBox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        keysBar = ui.softkeys("קטעים", "דף: 2/8 · גלילה: 0", "חזרה")
        if (ui.showKeys) frame.addView(keysBar)

        val o = opened
        when {
            o != null -> show(o)
            error != null -> showError()
            else -> load()
        }
        return frame
    }

    private fun load() {
        if (loading) return
        loading = true
        val made = content()
        contentKey = made
        titleView.text = "טוען…"
        val started = System.currentTimeMillis()
        thread(name = "open") {
            val r = runCatching { Catalog.open(act, p, act.day(), id) }
            main.post {
                loading = false
                val o = r.getOrNull()
                if (o == null) {
                    error = r.exceptionOrNull()?.let { "לא הצלחתי לפתוח את התפילה." } ?: "אין מה להציג כאן היום."
                    r.exceptionOrNull()?.let { android.util.Log.e("siduri", "open $id", it) }
                    showError()
                } else {
                    opened = o
                    android.util.Log.i("siduri", "[siduri] opened $id in ${System.currentTimeMillis() - started}ms, ${o.rendered.items.size} items")
                    show(o)
                }
            }
        }
    }

    private fun showError() {
        titleView.text = Catalog.titleOf(act, id)
        list.adapter = null
        special?.let { list.removeHeaderView(it) }
        val msg = ui.text(error ?: "", ui.bodySp + 1, ui.t.readerText).apply {
            gravity = Gravity.CENTER; setPadding(ui.dp(16), ui.dp(40), ui.dp(16), ui.dp(40))
        }
        list.addHeaderView(msg, null, false)
        list.adapter = Adapter(emptyList())
    }

    private fun show(o: Catalog.Opened) {
        titleView.text = o.title
        if (list.headerViewsCount == 0 && p.specialLine && id in Siddur.SERVICE_NAMES) {
            val line = Today.special(id, act.day().flagsFor(id))
            if (line.isNotEmpty()) {
                special = ui.text("היום: $line", ui.subSp + 1, ui.t.readerInstr, bold = true).apply {
                    gravity = Gravity.CENTER
                    setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
                    background = ui.rounded(Ui.blend(ui.t.readerBg, ui.t.readerAccent, 0.10f), 10)
                }
                list.addHeaderView(special, null, false)
            }
        }
        adapter = Adapter(o.rendered.items)
        list.adapter = adapter
        keep?.let { (f, top) -> keep = null; jump(f, top) }
        if (!restored) {
            restored = true
            val target = section?.let { s -> com.siduri.app.prayer.OpenRequest.matchLabel(s, o.rendered.sections) }?.takeIf { it >= 0 }
            when {
                target != null -> toItem(o.rendered.nav[target])
                // the book of תהילים goes on from where it was; a prayer only if the settings ask for it
                p.resume || id == com.siduri.app.prayer.Tehillim.ID_ALL -> p.position(key())
                    ?.takeIf { it.third == dayKey || id == com.siduri.app.prayer.Tehillim.ID_ALL || id.startsWith("mine:") }?.let {
                        if (it.first < o.rendered.items.size) jump(pos(it.first), it.second)
                    }
            }
        }
        list.post { android.util.Log.i("siduri", "[siduri] $id begins at ${topPos()}, section ${sectionView.text}, resume=${p.resume}") }
        list.post { list.requestFocus(); onScrolled() }
    }

    /**
     * Puts list position [position] at [y] from the top. Right after a new adapter, ListView
     * (with keys, not touch) only brings the item into view, so it is done again after the layout.
     */
    private fun jump(position: Int, y: Int) {
        glide.stop()
        android.util.Log.i("siduri", "[siduri] jump to $position/${list.count} y=$y touch=${list.isInTouchMode}")
        moved()
        list.setSelectionFromTop(position, y)
        list.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                list.viewTreeObserver.removeOnGlobalLayoutListener(this)
                if (topPos() != position to y) list.setSelectionFromTop(position, y)
                list.post {
                    onScrolled()
                    android.util.Log.i("siduri", "[siduri] at ${topPos()}, section ${sectionView.text}")
                }
            }
        })
        list.requestLayout()
    }

    /**
     * The list position at the top of the screen and its top: the first child that is really
     * seen (ListView keeps the item above it while a few pixels of it lie under the padding).
     */
    private fun topPos(): Pair<Int, Int> {
        val edge = list.paddingTop + ui.dp(3)
        for (k in 0 until list.childCount) {
            val c = list.getChildAt(k)
            if (c.bottom > edge) return (list.firstVisiblePosition + k) to (c.top - list.paddingTop)
        }
        return list.firstVisiblePosition to 0
    }

    /** List position of item [i] (after the line of the day, if shown). */
    private fun pos(i: Int) = i + list.headerViewsCount
    private fun itemAt(position: Int) = (position - list.headerViewsCount).coerceAtLeast(0)
    private fun key() = "$id:${p.nusach}"

    private fun onScrolled() {
        val o = opened ?: return
        val first = itemAt(topPos().first)
        val nav = o.rendered.nav
        val s = Sections.current(nav, first)
        if (s != lastSection) {
            lastSection = s
            sectionView.text = if (s >= 0) o.rendered.sections[s] else ""
        }
        val total = o.rendered.items.size.coerceAtLeast(1)
        progress.set(((list.lastVisiblePosition - list.headerViewsCount + 1).toFloat() / total).coerceIn(0f, 1f))
    }

    /** Scrolling down hides the top bar, scrolling up or the beginning brings it back. */
    private fun follow() {
        if (!p.hideBar) return
        val first = list.firstVisiblePosition
        val top = list.getChildAt(0)?.top ?: return
        val (f, t) = seen
        seen = first to top
        if (first == 0 && top >= list.paddingTop - ui.dp(4)) { bar(true); return }
        if (android.os.SystemClock.uptimeMillis() < still) return
        if (first > f || (first == f && top < t)) bar(false) else if (first < f || top > t) bar(true)
    }

    private fun bar(on: Boolean) {
        if (on == barShown) return
        barShown = on
        android.util.Log.i("siduri", "[siduri] top bar ${if (on) "shown" else "hidden"}")
        topBox.animate().translationY(if (on) 0f else -barH.toFloat()).setDuration(150).start()
    }

    /** The list moves by itself now: the bar is shown, and stays until the next scrolling. */
    private fun moved() { still = android.os.SystemClock.uptimeMillis() + 500; bar(true) }

    // ---------- the text ----------

    private inner class Adapter(val items: List<Item>) : BaseAdapter() {
        private val texts = arrayOfNulls<CharSequence>(items.size)
        private val accents = arrayOfNulls<Boolean>(items.size)
        override fun getCount() = items.size
        override fun getItem(i: Int) = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getViewTypeCount() = 1
        // enabled, or ListView ignores setSelectionFromTop when it is driven by keys
        // (it only moves to "selectable" items); the selector is transparent
        override fun isEnabled(i: Int) = true
        override fun areAllItemsEnabled() = true

        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            val tv = (convert as? PrayerText) ?: PrayerText.make(act)
            val it = items[i]
            val text = texts[i] ?: Fonts.fit(p.font, it.text).let { s -> if (s.indexOf('<') >= 0 || s.indexOf('&') >= 0) Html.fromHtml(s.replace("\n", "<br>")) else s }
                .also { t -> texts[i] = t }
            val te = accents[i] ?: Teamim.has(text).also { h -> accents[i] = h }
            PrayerText.style(tv, ui, p, it.type, te, size)
            // a space before another passage, so that two of them do not read as one
            val gap = when (it.gap) { Item.PARAGRAPH -> 0.75f; Item.SMALL_GAP -> 0.2f; else -> 0f }
            if (gap > 0f) tv.setPadding(tv.paddingLeft, tv.paddingTop + (gap * tv.textSize).toInt(), tv.paddingRight, tv.paddingBottom)
            tv.text = text
            return tv
        }
    }

    // ---------- moving ----------

    /** What is seen of the text: without the bar, if it is shown (the room after the end is text too). */
    private fun viewH() = (list.height - ui.dp(7) - (if (barShown) barH else 0)).coerceAtLeast(ui.dp(100))
    /** A page, or a quarter of what is seen; the text goes on as long as the key is held. */
    private fun page(dir: Int) { glide.press(dir, viewH() - ui.dp(36), viewH() * 2); roll() }
    private fun step(dir: Int) { glide.press(dir, viewH() / 4, viewH() * 9 / 10); roll() }

    private val glide = Glide()
    private var rolling = false
    private var frameAt = 0L
    /** For the log: frames, those that came late, the longest wait and the longest work in one of them. */
    private var frames = 0
    private var late = 0
    private var longest = 0f
    private var heaviest = 0L
    private var moved = 0

    /**
     * One step of the text on every frame of the screen. (ListView's own smooth scrolling starts
     * over with each repeat of a held key, 20 times a second, and that is seen as sticking.)
     */
    private val frame = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            val ms = if (frameAt == 0L) 16.7f else ((nanos - frameAt) / 1e6f)
            if (frameAt != 0L) { frames++; if (ms > 25f) late++; longest = maxOf(longest, ms) }
            frameAt = nanos
            val t0 = System.nanoTime()
            // after a frame that came late: on from here, without a leap
            val px = glide.frame(ms.coerceIn(1f, 50f))
            if (px != 0) {
                if (list.canScrollVertically(if (px > 0) 1 else -1)) { list.scrollListBy(px); moved += px } else glide.stop()
            }
            heaviest = maxOf(heaviest, System.nanoTime() - t0)
            if (glide.moving && act.top() === this@ReaderPage) android.view.Choreographer.getInstance().postFrameCallback(this) else rest()
        }
    }

    private fun roll() {
        if (rolling) return
        rolling = true
        frameAt = 0L; frames = 0; late = 0; longest = 0f; heaviest = 0L; moved = 0
        android.view.Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun rest() {
        rolling = false
        android.util.Log.i("siduri", "[siduri] rolled $moved px in $frames frames, $late late, longest %.0f ms, heaviest work %.1f ms".format(java.util.Locale.US, longest, heaviest / 1e6))
    }

    private fun currentSection(): Int = opened?.let { Sections.current(it.rendered.nav, itemAt(topPos().first)) } ?: -1

    private fun section(dir: Int) {
        val nav = opened?.rendered?.nav ?: return
        val (fp, top) = topPos()
        val first = itemAt(fp)
        toItem((if (dir > 0) Sections.next(nav, first) else Sections.back(nav, first, top >= -ui.dp(4))) ?: return)
    }

    /** Item [i] at the top; the beginning is with the line of the day over it. */
    private fun toItem(i: Int) {
        jump(if (i == 0) 0 else pos(i), 0)
        list.post { onScrolled() }
    }

    fun sections() {
        val o = opened ?: return
        if (o.rendered.nav.isEmpty()) { ui.toast("אין קטעים בתפילה הזו"); return }
        ui.choose("קטעים", o.rendered.sections, currentSection(), numbered = true) { i -> toItem(o.rendered.nav[i]) }
    }

    private fun setSize(v: Int) {
        glide.stop()
        val (keep, top) = topPos()
        size = v.coerceIn(12, 48)
        still = android.os.SystemClock.uptimeMillis() + 500
        adapter?.notifyDataSetChanged()
        list.setSelectionFromTop(keep, top)
        ui.toast("גודל אותיות $size")
    }

    // ---------- automatic scrolling ----------

    private val tick = object : Runnable {
        override fun run() {
            // only while the prayer is seen: a menu, the notifications or another app over it stop it
            if (!auto || !act.inFront || act.top() !== this@ReaderPage) return
            if (!list.canScrollVertically(1)) { stopAuto(); return }
            // speed 1..10: about 10 to 100 dp a second, a pixel or a few at a time
            val now = android.os.SystemClock.uptimeMillis()
            autoRest += ui.dpf(speed * 10f) * (now - autoAt).coerceIn(0L, 100L) / 1000f
            autoAt = now
            val px = autoRest.toInt()
            if (px > 0) { autoRest -= px; list.scrollListBy(px) }
            main.postDelayed(this, 33)
        }
    }

    private var autoAt = 0L
    private var autoRest = 0f

    private fun startAuto() {
        if (auto) return
        glide.stop()
        auto = true
        act.keepScreenOn(true)
        ui.toast("גלילה אוטומטית, מהירות $speed. ▲▼ משנים, 0 עוצר")
        runAuto()
    }

    /** Goes on scrolling, if it is on and the prayer is in front. */
    private fun runAuto() {
        main.removeCallbacks(tick)
        autoAt = android.os.SystemClock.uptimeMillis()
        if (auto) main.postDelayed(tick, 33)
    }

    private fun stopAuto() {
        if (!auto) return
        auto = false
        main.removeCallbacks(tick)
        android.util.Log.i("siduri", "[siduri] auto scroll off at ${topPos()}")
    }

    // ---------- שמירת ערנות ----------

    private var clock: AlertClock? = null
    private val buzzer by lazy { Buzzer(act) }

    /**
     * Counts from the last key or touch, not from the last movement: the automatic scrolling
     * moves the text by itself, also when the one who prays has dozed off.
     */
    private val watch = object : Runnable {
        override fun run() {
            val c = clock ?: return
            val now = android.os.SystemClock.elapsedRealtime()
            // a menu or another window over the prayer: nothing is counted
            if (!act.inFront) c.poke(now)
            when (c.step(now)) {
                AlertClock.Cmd.START -> { android.util.Log.i("siduri", "[siduri] alert, auto=$auto"); buzzer.start() }
                AlertClock.Cmd.STOP -> { android.util.Log.i("siduri", "[siduri] alert ends"); buzzer.stop() }
                AlertClock.Cmd.NONE -> {}
            }
            main.postDelayed(this, 500)
        }
    }

    private fun startWatch() {
        stopWatch()
        if (!p.alert) return
        clock = AlertClock(p.alertMinutes * 60_000L, p.alertSeconds * 1000L, android.os.SystemClock.elapsedRealtime())
        main.postDelayed(watch, 500)
    }

    private fun stopWatch() {
        main.removeCallbacks(watch)
        if (clock != null) buzzer.stop()
        clock = null
    }

    override fun onUser() { clock?.poke(android.os.SystemClock.elapsedRealtime()) }

    override fun onWindowFocus(on: Boolean) {
        if (auto) android.util.Log.i("siduri", "[siduri] auto scroll ${if (on) "goes on" else "waits"} at ${topPos()}")
        if (on) runAuto() else { main.removeCallbacks(tick); glide.release() }
    }

    private fun speed(d: Int) {
        speed = (speed + d).coerceIn(1, 10)
        ui.toast("מהירות $speed")
    }

    // ---------- keys ----------

    override fun onKey(e: KeyEvent): Boolean {
        val k = e.keyCode
        val down = e.action == KeyEvent.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (k) {
            // a held key: the first press starts, and the text goes on until the key is up (Glide)
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (first) { if (auto) speed(1) else step(1) } else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { if (first) { if (auto) speed(-1) else step(-1) } else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_8 -> { if (first) page(1) else if (!down) glide.release(); return true }
            KeyEvent.KEYCODE_2 -> { if (first) page(-1) else if (!down) glide.release(); return true }
            // the text goes from right to left: the keys on the left (◀, 4) go on, those on the right go back
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_DPAD_LEFT -> { if (first) section(1); return true }
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_DPAD_RIGHT -> { if (first) section(-1); return true }
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (first) { if (auto) stopAuto() else sections() }
                return true
            }
            KeyEvent.KEYCODE_STAR -> { if (first) setSize(size - 2); return true }
            KeyEvent.KEYCODE_POUND -> { if (first) setSize(size + 2); return true }
            KeyEvent.KEYCODE_0 -> { if (first) { if (auto) stopAuto() else startAuto() }; return true }
            KeyEvent.KEYCODE_1 -> { if (first) { glide.stop(); list.setSelection(0); list.post { onScrolled() } }; return true }
            KeyEvent.KEYCODE_9 -> { if (first) { glide.stop(); list.setSelection(list.count - 1); list.post { onScrolled() } }; return true }
            KeyEvent.KEYCODE_MENU -> { if (e.action == KeyEvent.ACTION_UP) menu(); return true }
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP -> {
                val dir = if (k == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1
                when (p.volumeKeys) {
                    "page" -> { if (first) page(dir) else if (!down) glide.release(); return true }
                    "scroll", "speed" -> {
                        // up: start, or faster; down: slower
                        if (first) { if (!auto) { if (dir < 0) startAuto() } else speed(-dir) }
                        return true
                    }
                    else -> return false
                }
            }
        }
        return false
    }

    override fun onBack(): Boolean { stopAuto(); return false }

    /**
     * The menu key, and the menu button of a touch screen: the sections at once, or with automatic
     * scrolling beside them ([Device.prayerMenu]). Letters, font and the alert are in the settings.
     */
    private fun menu() {
        if (Device.prayerMenu(act, p) == "sections") { sections(); return }
        val items = listOf(
            "קטעים" to { sections() },
            (if (auto) "עצירת הגלילה" else "גלילה אוטומטית") to { if (auto) stopAuto() else startAuto() },
        )
        ui.choose("תפריט", items.map { it.first }) { i -> items[i].second() }
    }

    // ---------- touch ----------

    private fun touch() {
        var scaling = false
        var startSize = size
        val scale = ScaleGestureDetector(act, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { scaling = true; startSize = size; return true }
            // false: the factor keeps counting from the start of the gesture
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val want = Math.round(startSize * d.scaleFactor).coerceIn(12, 48)
                if (want != size) setSizeQuiet(want)
                return false
            }
        })
        val tap = GestureDetector(act, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(ev: MotionEvent): Boolean {
                if (auto) { stopAuto(); return true }
                if (!p.tapPaging) return false
                val h = list.height
                when {
                    ev.y < h / 3f -> page(-1)
                    ev.y > h * 2 / 3f -> page(1)
                }
                glide.release()
                return true
            }
        })
        list.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) glide.stop()
            scale.onTouchEvent(ev)
            tap.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                val was = scaling; scaling = false
                if (was) return@setOnTouchListener true
            }
            scaling
        }
    }

    private fun setSizeQuiet(v: Int) {
        val (keep, top) = topPos()
        size = v
        still = android.os.SystemClock.uptimeMillis() + 500
        adapter?.notifyDataSetChanged()
        list.setSelectionFromTop(keep, top)
    }

    // ---------- life ----------

    private fun savePosition() {
        if (opened == null || !::list.isInitialized) return
        val (first, top) = topPos()
        if (first < list.headerViewsCount) p.setPosition(key(), 0, 0, dayKey)
        else p.setPosition(key(), itemAt(first), top, dayKey)
        if (id.startsWith("teh:")) currentSection().takeIf { it >= 0 }?.let { s ->
            opened?.rendered?.sections?.getOrNull(s)?.let { label -> chapterOf(label)?.let { p.tehillimLast = it } }
        }
    }

    private fun chapterOf(label: String): Int? {
        if (!label.startsWith("פרק ")) return null
        val h = label.removePrefix("פרק ").trim()
        return (1..150).firstOrNull { com.siduri.app.prayer.Tehillim.hebNum(it) == h }
    }

    /** Size and speed changed with keys are kept quietly (a setting's change would build every page again). */
    private fun saveReading() { p.saveReading(size, speed) }

    override fun onShown() { act.keepScreenOn(true); startWatch() }
    override fun onHidden() { glide.stop(); stopAuto(); stopWatch(); savePosition(); saveReading(); act.keepScreenOn(false) }
    override fun onPause() { glide.stop(); stopAuto(); stopWatch(); savePosition(); saveReading() }
    override fun onResume() { startWatch() }
}

/** A thin bar: how far into the prayer the screen is. */
class ProgressLine(ctx: android.content.Context, private val bg: Int, private val fg: Int) : View(ctx) {
    private var f = 0f
    private val paint = Paint()
    fun set(v: Float) { if (kotlin.math.abs(v - f) > 0.002f) { f = v; invalidate() } }
    override fun onDraw(c: Canvas) {
        paint.color = bg
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.color = fg
        // right to left
        c.drawRect(width * (1 - f), 0f, width.toFloat(), height.toFloat(), paint)
    }
}
