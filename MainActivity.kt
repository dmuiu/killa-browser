package ro.killa.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLEncoder

data class Engine(val name: String, val search: String, val home: String)

class Tab(val web: WebView?, var title: String, val incognito: Boolean) {
    var home = true
}

private class Tile(val label: String, val icon: String, val color: Int, val action: () -> Unit)

private val AD_HOSTS = listOf(
    "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
    "adnxs.com", "taboola.com", "outbrain.com", "criteo.com", "moatads.com",
    "scorecardresearch.com", "amazon-adsystem.com", "pubmatic.com", "rubiconproject.com",
    "openx.net", "adsrvr.org", "smartadserver.com"
)

private fun isAd(url: String): Boolean {
    val host = Uri.parse(url).host ?: return false
    return AD_HOSTS.any { host == it || host.endsWith(".$it") }
}

class MainActivity : Activity() {

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val REQ_BG = 42
    private val GREEN = Color.parseColor("#34A853")

    private val engines = listOf(
        Engine("Google", "https://www.google.com/search?q=", "https://www.google.com"),
        Engine("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com"),
        Engine("Bing", "https://www.bing.com/search?q=", "https://www.bing.com"),
        Engine("Brave", "https://search.brave.com/search?q=", "https://search.brave.com")
    )

    private val tabs = ArrayList<Tab>()
    private var cur: Tab? = null
    private val history = ArrayList<String>()
    private val bookmarks = ArrayList<String>()
    private lateinit var prefs: SharedPreferences
    private var dark = true
    private var lang = ""
    private var webError: String? = null
    private var inPanel = false
    private var panelBuilder: (() -> View)? = null
    private var blockedCount = 0

    private lateinit var root: LinearLayout
    private lateinit var urlBar: EditText
    private lateinit var tabCount: TextView
    private lateinit var progress: ProgressBar
    private lateinit var content: FrameLayout
    private lateinit var bottom: LinearLayout
    private lateinit var btnBack: TextView
    private lateinit var btnFwd: TextView

    private fun tr(ro: String, en: String): String = if (lang == "en") en else ro
    private fun bg(): Int = if (dark) Color.parseColor("#101114") else Color.WHITE
    private fun surface(): Int = if (dark) Color.parseColor("#1F2023") else Color.parseColor("#F1F3F4")
    private fun text(): Int = if (dark) Color.parseColor("#E8EAED") else Color.parseColor("#202124")
    private fun muted(): Int = if (dark) Color.parseColor("#9AA0A6") else Color.parseColor("#5F6368")
    private fun engine(): Engine = engines[prefs.getInt("engine", 0)]
    private fun adBlockOn(): Boolean = prefs.getBoolean("adblock", true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            prefs = getSharedPreferences("killa", MODE_PRIVATE)
            dark = prefs.getBoolean("dark", true)
            lang = prefs.getString("lang", "") ?: ""
            blockedCount = prefs.getInt("blocked", 0)
            loadList("history", history)
            loadList("bookmarks", bookmarks)
            buildUi()
            newTab(false)
            if (lang.isEmpty()) askLanguage(false)
        } catch (e: Throwable) {
            val tv = TextView(this)
            tv.text = "Eroare la pornire:\n\n" + e.stackTraceToString()
            tv.setPadding(32, 32, 32, 32)
            tv.setTextIsSelectable(true)
            val sv = ScrollView(this)
            sv.addView(tv)
            setContentView(sv)
        }
    }

    private fun loadList(key: String, list: ArrayList<String>) {
        val s = prefs.getString(key, "") ?: ""
        list.addAll(s.split("\n").filter { it.isNotBlank() })
    }

    private fun saveList(key: String, list: List<String>) {
        prefs.edit().putString(key, list.joinToString("\n")).apply()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun pill(color: Int, radius: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radius).toFloat()
        return d
    }

    private fun lp(w: Int, h: Int, topDp: Int = 0, bottomDp: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h)
        p.topMargin = dp(topDp)
        p.bottomMargin = dp(bottomDp)
        return p
    }

    private fun addSpaced(col: LinearLayout, v: View) {
        col.addView(v, lp(MATCH, WRAP, 0, 8))
    }

    private fun scroll(col: View): ScrollView {
        val s = ScrollView(this)
        s.addView(col)
        return s
    }

    private fun buildUi() {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(12), dp(10), dp(12), dp(8))

        urlBar = EditText(this)
        urlBar.setSingleLine(true)
        urlBar.textSize = 15f
        urlBar.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        urlBar.imeOptions = EditorInfo.IME_ACTION_GO
        urlBar.setPadding(dp(18), 0, dp(18), 0)
        urlBar.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) {
                go(urlBar.text.toString())
                true
            } else {
                false
            }
        }
        top.addView(urlBar, LinearLayout.LayoutParams(0, dp(46), 1f))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.visibility = View.GONE

        content = FrameLayout(this)

        bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER
        btnBack = navBtn("←") { goBack() }
        btnFwd = navBtn("→") { forward() }
        navBtn("⌂") { goHome() }
        tabCount = navBtn("1") { openPanel { tabsPanel() } }
        tabCount.setTypeface(null, Typeface.BOLD)
        navBtn("⋮") { v -> showMenu(v) }

        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(progress, LinearLayout.LayoutParams(MATCH, dp(2)))
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(bottom, LinearLayout.LayoutParams(MATCH, dp(56)))
        setContentView(root)
        applyTheme()
    }

    private fun navBtn(label: String, onTap: (View) -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 22f
        tv.gravity = Gravity.CENTER
        tv.isClickable = true
        tv.setOnClickListener { onTap(tv) }
        tv.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f)
        bottom.addView(tv)
        return tv
    }

    private fun applyTheme() {
        root.setBackgroundColor(bg())
        window.statusBarColor = bg()
        window.navigationBarColor = bg()
        bottom.setBackgroundColor(bg())
        urlBar.background = pill(surface(), 24)
        urlBar.setTextColor(text())
        urlBar.setHintTextColor(muted())
        urlBar.hint = tr("Caută sau scrie o adresă", "Search or type a URL")
        for (i in 0 until bottom.childCount) {
            (bottom.getChildAt(i) as TextView).setTextColor(text())
        }
        progress.progressTintList = ColorStateList.valueOf(GREEN)
        refreshPanel()
        refresh()
    }

    private fun refreshPanel() {
        val p = panelBuilder
        if (inPanel && p != null) {
            setPanelView(p())
        } else {
            cur?.let { show(it) }
        }
    }

    private fun askLanguage(cancelable: Boolean) {
        AlertDialog.Builder(this)
            .setTitle("Alege limba / Choose language")
            .setCancelable(cancelable)
            .setPositiveButton("Română") { _, _ -> setLang("ro") }
            .setNegativeButton("English") { _, _ -> setLang("en") }
            .show()
    }

    private fun setLang(code: String) {
        lang = code
        prefs.edit().putString("lang", code).apply()
        recreate()
    }

    private fun newTab(incognito: Boolean): Tab {
        val wv: WebView? = try {
            WebView(this).also {
                it.settings.javaScriptEnabled = true
                it.settings.domStorageEnabled = true
            }
        } catch (e: Throwable) {
            webError = e.message ?: "WebView"
            null
        }

        val tab = Tab(wv, tr("Filă nouă", "New tab"), incognito)

        if (wv != null) {
            wv.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val u = request?.url?.toString()
                    if (u != null && adBlockOn() && isAd(u)) {
                        blockedCount++
                        prefs.edit().putInt("blocked", blockedCount).apply()
                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    val t: String = view?.title ?: ""
                    tab.title = if (t.isBlank()) (pageUrl ?: tab.title) else t
                    if (!tab.incognito && pageUrl != null && pageUrl != "about:blank") {
                        addHistory(pageUrl)
                    }
                    refresh()
                }
            }
            wv.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, p: Int) {
                    if (tab === cur) {
                        progress.progress = p
                        progress.visibility = if (p >= 100) View.GONE else View.VISIBLE
                    }
                }
            }
        }

        tabs.add(tab)
        show(tab)
        return tab
    }

    private fun setPanelView(v: View) {
        content.removeAllViews()
        content.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun openPanel(build: () -> View) {
        inPanel = true
        panelBuilder = build
        setPanelView(build())
        refresh()
    }

    private fun closePanel() {
        val t = cur ?: return
        show(t)
    }

    private fun show(tab: Tab) {
        inPanel = false
        panelBuilder = null
        cur = tab
        val v: View = if (tab.home) homePanel() else (tab.web ?: homePanel())
        setPanelView(v)
        progress.visibility = View.GONE
        refresh()
    }

    private fun refresh() {
        tabCount.text = tabs.size.toString()
        val t = cur ?: return
        if (!urlBar.hasFocus()) {
            urlBar.setText(if (t.home) "" else (t.web?.url ?: ""))
        }
        val w = t.web
        val canBack = !t.home && w != null && w.canGoBack()
        val canFwd = !t.home && w != null && w.canGoForward()
        btnBack.alpha = if (canBack) 1f else 0.35f
        btnFwd.alpha = if (canFwd) 1f else 0.35f
    }

    private fun openUrl(url: String) {
        val t = cur ?: return
        val w = t.web
        if (w == null) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Throwable) {
                toast(tr("Nu pot deschide linkul", "Can't open the link"))
            }
            return
        }
        t.home = false
        w.loadUrl(url)
        show(t)
    }

    private fun goBack() {
        val t = cur ?: return
        val w = t.web
        if (t.home || w == null) return
        if (w.canGoBack()) {
            w.goBack()
        } else {
            t.home = true
            show(t)
        }
    }

    private fun forward() {
        val t = cur ?: return
        val w = t.web ?: return
        if (!t.home && w.canGoForward()) w.goForward()
    }

    private fun goHome() {
        val t = cur ?: return
        t.home = true
        show(t)
    }

    private fun reload() {
        val t = cur ?: return
        val w = t.web
        if (!t.home && w != null) w.reload()
    }

    private fun go(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val url = when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            text.contains(".") && !text.contains(" ") -> "https://$text"
            else -> engine().search + URLEncoder.encode(text, "UTF-8")
        }
        openUrl(url)
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlBar.windowToken, 0)
        urlBar.clearFocus()
    }

    private fun closeTab(t: Tab) {
        if (tabs.size == 1) {
            t.web?.loadUrl("about:blank")
            t.home = true
            show(t)
            return
        }
        val wasCur = t === cur
        val i = tabs.indexOf(t)
        tabs.remove(t)
        t.web?.destroy()
        if (wasCur) show(tabs[maxOf(0, i - 1)]) else refresh()
    }

    private fun closeAll() {
        content.removeAllViews()
        for (t in tabs) t.web?.destroy()
        tabs.clear()
        cur = null
        inPanel = false
        newTab(false)
    }

    private fun header(title: String, onBack: () -> Unit): LinearLayout {
        val h = LinearLayout(this)
        h.orientation = LinearLayout.HORIZONTAL
        h.gravity = Gravity.CENTER_VERTICAL
        val back = TextView(this)
        back.text = "←"
        back.textSize = 24f
        back.setTextColor(text())
        back.setPadding(dp(4), 0, dp(16), 0)
        back.setOnClickListener { onBack() }
        h.addView(back)
        val t = TextView(this)
        t.text = title
        t.textSize = 20f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(text())
        h.addView(t)
        return h
    }

    private fun section(col: LinearLayout, title: String) {
        val t = TextView(this)
        t.text = title.uppercase()
        t.textSize = 12f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(muted())
        col.addView(t, lp(MATCH, WRAP, 18, 8))
    }

    private fun row(title: String, subtitle: String? = null, onClick: () -> Unit = {}): LinearLayout {
        val item = LinearLayout(this)
        item.orientation = LinearLayout.VERTICAL
        item.background = pill(surface(), 14)
        item.setPadding(dp(16), dp(14), dp(16), dp(14))
        item.setOnClickListener { onClick() }
        val t = TextView(this)
        t.text = title
        t.textSize = 16f
        t.setTextColor(text())
        item.addView(t)
        if (subtitle != null) {
            val s = TextView(this)
            s.text = subtitle
            s.textSize = 13f
            s.setTextColor(muted())
            item.addView(s)
        }
        return item
    }

    private fun switchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val item = LinearLayout(this)
        item.orientation = LinearLayout.HORIZONTAL
        item.gravity = Gravity.CENTER_VERTICAL
        item.background = pill(surface(), 14)
        item.setPadding(dp(16), dp(14), dp(16), dp(14))

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.text = title
        t.textSize = 16f
        t.setTextColor(text())
        texts.addView(t)
        if (subtitle != null) {
            val s = TextView(this)
            s.text = subtitle
            s.textSize = 13f
            s.setTextColor(muted())
            texts.addView(s)
        }

        val sw = Switch(this)
        sw.isChecked = checked
        item.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        item.addView(sw)
        item.setOnClickListener { sw.toggle() }
        sw.setOnCheckedChangeListener { _, c -> onChange(c) }
        return item
    }

    private fun pillButton(label: String, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 15f
        b.gravity = Gravity.CENTER
        b.setTypeface(null, Typeface.BOLD)
        b.setTextColor(Color.WHITE)
        b.background = pill(GREEN, 24)
        b.setPadding(dp(16), dp(14), dp(16), dp(14))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun tabsPanel(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        addSpaced(col, header(tr("File (${tabs.size})", "Tabs (${tabs.size})")) { closePanel() })
        addSpaced(col, pillButton(tr("+ Filă nouă", "+ New tab")) { newTab(false) })

        for (t in tabs) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            card.background = pill(if (t === cur) Color.parseColor("#2A3B2E") else surface(), 16)
            card.setPadding(dp(14), dp(12), dp(8), dp(12))
            card.setOnClickListener { show(t) }

            val info = LinearLayout(this)
            info.orientation = LinearLayout.VERTICAL
            val title = TextView(this)
            title.text = if (t.title.isBlank()) tr("Filă nouă", "New tab") else t.title
            title.maxLines = 1
            title.ellipsize = android.text.TextUtils.TruncateAt.END
            title.textSize = 15f
            title.setTextColor(text())
            info.addView(title)
            val url = TextView(this)
            url.text = if (t.home) tr("Pagina de start", "Start page") else (t.web?.url ?: "")
            url.maxLines = 1
            url.ellipsize = android.text.TextUtils.TruncateAt.END
            url.textSize = 12f
            url.setTextColor(muted())
            info.addView(url)
            card.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))

            val x = TextView(this)
            x.text = "✕"
            x.textSize = 16f
            x.setTextColor(muted())
            x.setPadding(dp(12), dp(4), dp(8), dp(4))
            x.setOnClickListener {
                closeTab(t)
                if (inPanel) openPanel { tabsPanel() }
            }
            card.addView(x)

            addSpaced(col, card)
        }

        addSpaced(col, pillButton(tr("Închide toate filele", "Close all tabs")) { closeAll() })
        return scroll(col)
    }

    private fun settingsPanel(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        addSpaced(col, header(tr("Setări", "Settings")) { closePanel() })

        section(col, tr("General", "General"))
        addSpaced(col, row(
            tr("Limbă", "Language"),
            if (lang == "en") "English" else "Română"
        ) { askLanguage(true) })
        addSpaced(col, row(
            tr("Motor de căutare", "Search engine"),
            engine().name
        ) { showEngines() })
        addSpaced(col, switchRow(
            tr("Temă întunecată", "Dark theme"), null, dark
        ) { on ->
            dark = on
            prefs.edit().putBoolean("dark", on).apply()
            applyTheme()
        })
        addSpaced(col, row(
            tr("Fundal pagină de start", "Home background"),
            tr("Alege o imagine din galerie", "Choose an image from your gallery")
        ) { pickBackground() })
        addSpaced(col, row(
            tr("Resetează fundalul", "Reset background")
        ) { resetBackground() })

        section(col, tr("Confidențialitate", "Privacy"))
        addSpaced(col, switchRow(
            tr("Blocare reclame și trackere", "Ad and tracker blocking"),
            tr("Blocate: $blockedCount", "Blocked: $blockedCount"),
            adBlockOn()
        ) { on -> prefs.edit().putBoolean("adblock", on).apply() })
        addSpaced(col, row(
            tr("Șterge istoricul", "Clear history")
        ) {
            history.clear()
            saveList("history", history)
            toast(tr("Istoricul a fost șters", "History cleared"))
        })

        section(col, tr("Despre", "About"))
        addSpaced(col, row(
            "Killa Browser",
            "Versiunea 1.0.0 · Motor WebView (Chromium)"
        ))
        return scroll(col)
    }

    private fun extensionsPanel(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(24))
        addSpaced(col, header(tr("Extensii", "Extensions")) { closePanel() })

        addSpaced(col, switchRow(
            tr("Blocare reclame și trackere", "Ad and tracker blocker"),
            tr("Blocate până acum: $blockedCount", "Blocked so far: $blockedCount"),
            adBlockOn()
        ) { on -> prefs.edit().putBoolean("adblock", on).apply() })

        val note = TextView(this)
        note.text = tr(
            "Killa are blocare integrată pentru reclame și trackere. Extensiile Chrome sau Firefox nu pot rula în acest motor.",
            "Killa has built-in ad and tracker blocking. Chrome or Firefox extensions can't run in this engine."
        )
        note.textSize = 13f
        note.setTextColor(muted())
        addSpaced(col, note)
        return scroll(col)
    }

    private fun homeBg(): File? {
        val p = prefs.getString("bg", "") ?: ""
        if (p.isEmpty()) return null
        val f = File(p)
        return if (f.exists()) f else null
    }

    private fun pickBackground() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        startActivityForResult(i, REQ_BG)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_BG || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val out = File(filesDir, "home_bg.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            }
            prefs.edit().putString("bg", out.absolutePath).apply()
            toast(tr("Fundal salvat", "Background saved"))
            refreshPanel()
        } catch (e: Throwable) {
            toast(tr("Nu pot încărca imaginea", "Can't load the image"))
        }
    }

    private fun resetBackground() {
        val p = prefs.getString("bg", "") ?: ""
        if (p.isNotEmpty()) File(p).delete()
        prefs.edit().remove("bg").apply()
        toast(tr("Fundal resetat", "Background reset"))
        refreshPanel()
    }

    private fun homePanel(): View {
        val frame = FrameLayout(this)
        frame.setBackgroundColor(bg())

        val bgFile = homeBg()
        if (bgFile != null) {
            val iv = ImageView(this)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(android.graphics.BitmapFactory.decodeFile(bgFile.absolutePath))
            frame.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
            val shade = View(this)
            shade.setBackgroundColor(if (dark) Color.parseColor("#B0000000") else Color.parseColor("#80FFFFFF"))
            frame.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(28), dp(20), dp(20))

        val title = TextView(this)
        title.text = "Killa"
        title.textSize = 34f
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(GREEN)
        col.addView(title)

        val search = TextView(this)
        search.text = tr("Caută pe ${engine().name} sau scrie o adresă", "Search ${engine().name} or type a URL")
        search.textSize = 15f
        search.setTextColor(muted())
        search.background = pill(surface(), 24)
        search.setPadding(dp(18), dp(14), dp(18), dp(14))
        search.setOnClickListener {
            urlBar.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(urlBar, 0)
        }
        col.addView(search, lp(MATCH, WRAP, 18, 24))

        val err = webError
        if (err != null) {
            val note = TextView(this)
            note.text = tr(
                "Motorul de pagini nu pornește pe telefonul ăsta. Site-urile se deschid în browserul telefonului.",
                "The page engine doesn't start on this phone. Sites open in your phone's browser."
            )
            note.textSize = 13f
            note.setTextColor(muted())
            col.addView(note, lp(MATCH, WRAP, 0, 16))
        }

        val tiles = listOf(
            Tile(engine().name, "G", GREEN) { openUrl(engine().home) },
            Tile("YouTube", "▶", Color.parseColor("#E53935")) { openUrl("https://www.youtube.com") },
            Tile("Wikipedia", "W", Color.parseColor("#5F6368")) { openUrl("https://ro.wikipedia.org") },
            Tile(tr("Istoric", "History"), "⟲", Color.parseColor("#5F6368")) { showHistory() },
            Tile(tr("Marcaje", "Bookmarks"), "★", Color.parseColor("#F9AB00")) { showBookmarks() },
            Tile(tr("Incognito", "Incognito"), "◐", Color.parseColor("#6A5ACD")) { newTab(true) },
            Tile(tr("Filă nouă", "New tab"), "+", Color.parseColor("#34A853")) { newTab(false) },
            Tile(tr("Setări", "Settings"), "⚙", Color.parseColor("#5F6368")) { openPanel { settingsPanel() } }
        )
        for (chunk in tiles.chunked(4)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (t in chunk) {
                row.addView(tileView(t), LinearLayout.LayoutParams(0, WRAP, 1f))
            }
            col.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = pill(surface(), 18)
        card.setPadding(dp(16), dp(14), dp(16), dp(14))

        val cardTitle = TextView(this)
        cardTitle.text = tr("Date salvate", "Saved data")
        cardTitle.textSize = 15f
        cardTitle.setTypeface(null, Typeface.BOLD)
        cardTitle.setTextColor(text())

        val cardBody = TextView(this)
        cardBody.text = tr(
            "Istoric: ${history.size} pagini\nMarcaje: ${bookmarks.size} salvate\nReclame blocate: $blockedCount",
            "History: ${history.size} pages\nBookmarks: ${bookmarks.size} saved\nAds blocked: $blockedCount"
        )
        cardBody.textSize = 14f
        cardBody.setTextColor(muted())
        cardBody.setPadding(0, dp(6), 0, 0)

        card.addView(cardTitle)
        card.addView(cardBody)
        col.addView(card, lp(MATCH, WRAP, 22, 0))

        frame.addView(scroll(col), FrameLayout.LayoutParams(MATCH, MATCH))
        return frame
    }

    private fun tileView(t: Tile): View {
        val item = LinearLayout(this)
        item.orientation = LinearLayout.VERTICAL
        item.gravity = Gravity.CENTER_HORIZONTAL
        item.setPadding(0, dp(8), 0, dp(8))
        item.setOnClickListener { t.action() }

        val circle = TextView(this)
        circle.text = t.icon
        circle.textSize = 20f
        circle.gravity = Gravity.CENTER
        circle.setTextColor(Color.WHITE)
        circle.background = pill(t.color, 28)
        item.addView(circle, LinearLayout.LayoutParams(dp(56), dp(56)))

        val label = TextView(this)
        label.text = t.label
        label.textSize = 12f
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.setTextColor(text())
        label.setPadding(0, dp(6), 0, 0)
        item.addView(label)
        return item
    }

    private fun addHistory(url: String) {
        history.remove(url)
        history.add(0, url)
        while (history.size > 200) history.removeAt(history.size - 1)
        saveList("history", history)
    }

    private fun addBookmark() {
        val t = cur
        val url = if (t != null && !t.home) t.web?.url else null
        if (url == null) {
            toast(tr("Deschide mai întâi o pagină", "Open a page first"))
            return
        }
        if (!bookmarks.contains(url)) {
            bookmarks.add(0, url)
            saveList("bookmarks", bookmarks)
        }
        toast(tr("Marcaj salvat", "Bookmark saved"))
    }

    private fun sharePage() {
        val url = cur?.takeIf { !it.home }?.web?.url
        if (url == null) {
            toast(tr("Deschide mai întâi o pagină", "Open a page first"))
            return
        }
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, url)
        startActivity(Intent.createChooser(i, tr("Distribuie", "Share")))
    }

    private fun showHistory() {
        if (history.isEmpty()) {
            info(tr("Istoric", "History"), tr("Nu ai pagini în istoric încă.", "No pages in history yet."))
            return
        }
        val items: List<CharSequence> = history
        AlertDialog.Builder(this)
            .setTitle(tr("Istoric", "History"))
            .setItems(items.toTypedArray()) { _, w -> openUrl(items[w].toString()) }
            .setNegativeButton(tr("Închide", "Close"), null)
            .show()
    }

    private fun showBookmarks() {
        val b = AlertDialog.Builder(this).setTitle(tr("Marcaje", "Bookmarks"))
        if (bookmarks.isEmpty()) {
            b.setMessage(tr("Nu ai marcaje încă.", "No bookmarks yet."))
        } else {
            val items: List<CharSequence> = bookmarks
            b.setItems(items.toTypedArray()) { _, w -> openUrl(items[w].toString()) }
        }
        b.setPositiveButton(tr("Marchează pagina", "Bookmark this page")) { _, _ -> addBookmark() }
        b.setNegativeButton(tr("Închide", "Close"), null)
        b.show()
    }

    private fun showEngines() {
        val names = engines.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(tr("Motor de căutare", "Search engine"))
            .setSingleChoiceItems(names, prefs.getInt("engine", 0)) { d, which ->
                prefs.edit().putInt("engine", which).apply()
                d.dismiss()
                refreshPanel()
            }
            .setNegativeButton(tr("Anulează", "Cancel"), null)
            .show()
    }

    private fun showMenu(anchor: View) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, tr("Filă nouă", "New tab"))
        pm.menu.add(0, 2, 1, tr("Filă incognito", "New incognito tab"))
        pm.menu.add(0, 3, 2, tr("Istoric", "History"))
        pm.menu.add(0, 4, 3, tr("Marcaje", "Bookmarks"))
        pm.menu.add(0, 5, 4, tr("Marchează pagina", "Bookmark this page"))
        pm.menu.add(0, 6, 5, tr("Extensii", "Extensions"))
        pm.menu.add(0, 7, 6, tr("Distribuie pagina", "Share page"))
        pm.menu.add(0, 8, 7, tr("Reîncarcă", "Reload"))
        pm.menu.add(0, 9, 8, tr("Setări", "Settings"))
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> newTab(false)
                2 -> newTab(true)
                3 -> showHistory()
                4 -> showBookmarks()
                5 -> addBookmark()
                6 -> openPanel { extensionsPanel() }
                7 -> sharePage()
                8 -> reload()
                9 -> openPanel { settingsPanel() }
            }
            true
        }
        pm.show()
    }

    private fun info(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onBackPressed() {
        if (inPanel) {
            closePanel()
            return
        }
        val t = cur
        if (t != null && !t.home) {
            goBack()
        } else {
            super.onBackPressed()
        }
    }
}
