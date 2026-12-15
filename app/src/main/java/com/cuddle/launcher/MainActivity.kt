package com.cuddle.launcher

import android.Manifest
import android.app.ActivityManager
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var look: CuddleTheme
    private var allApps: List<AppInfo> = emptyList()
    private val stickers = mutableListOf<Sticker>()

    private lateinit var homeAdapter: IconAdapter
    private lateinit var drawerAdapter: IconAdapter
    private lateinit var homeGrid: RecyclerView
    private lateinit var dockRow: LinearLayout
    private lateinit var drawer: FrameLayout
    private lateinit var drawerList: RecyclerView
    private lateinit var searchInput: EditText
    private lateinit var contactsBox: LinearLayout
    private lateinit var webRow: TextView
    private lateinit var stickerLayer: FrameLayout
    private lateinit var batteryText: TextView
    private lateinit var ramText: TextView

    private var drawerOpen = false
    private var stickerDragging = false
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = showBattery(i)
    }

    private val gestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null || stickerDragging) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) > abs(dx) && abs(velocityY) > 700) {
                    if (dy < -dp(70) && !drawerOpen && !homeGrid.canScrollVertically(1)) {
                        openDrawer(false); return true
                    }
                    if (dy > dp(70) && drawerOpen && !drawerList.canScrollVertically(-1)) {
                        closeDrawer(); return true
                    }
                }
                return false
            }
        })
    }

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        look = Themes.all[prefs.themeIndex.coerceIn(0, Themes.all.size - 1)]
        stickers.clear()
        stickers.addAll(prefs.stickers)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !look.dark
            isAppearanceLightNavigationBars = !look.dark
        }
        setContentView(buildUi())

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerOpen) closeDrawer()
            }
        })
        main.postDelayed({ maybeAskDefault() }, 1200)
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        )?.let { showBattery(it) }
        updateRam()
        reloadApps()
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) { }
    }

    override fun onStop() {
        super.onStop()
        closeDrawer(animate = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home button pressed while already on the home screen.
        closeDrawer()
        homeGrid.smoothScrollToPosition(0)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    // ---------- UI ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float) =
        android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private fun iconPx() = dp(listOf(44, 52, 60)[prefs.iconSize.coerceIn(0, 2)])

    private fun card(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(look.text)
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(10), dp(8), dp(10))
        background = rounded(look.card, dp(18).toFloat())
        setOnClickListener { onClick() }
    }

    private fun row(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(look.text)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = rounded(look.card, dp(14).toFloat())
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(6) }
    }

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.addView(WallpaperView(this, look), FrameLayout.LayoutParams(-1, -1))

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Clock + date
        val clock = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 58f
            setTextColor(look.text)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setOnClickListener { safeStart(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)) }
        }
        val date = TextClock(this).apply {
            format12Hour = "EEEE, d MMMM"
            format24Hour = "EEEE, d MMMM"
            textSize = 15f
            setTextColor(look.text)
            gravity = Gravity.CENTER
        }
        content.addView(clock, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        content.addView(date, LinearLayout.LayoutParams(-1, -2))

        // Tool widgets
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        batteryText = card("🔋 --%") { safeStart(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
        ramText = card("🚀 Boost") { boost() }
        val menu = card("✨\nMenu") { showMenu() }
        tools.addView(batteryText, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        tools.addView(ramText, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        tools.addView(menu, LinearLayout.LayoutParams(0, -2, 0.7f))
        content.addView(tools, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        // Search bar
        val search = card("🔍  Search apps, contacts, web") { openDrawer(true) }.apply {
            gravity = Gravity.CENTER_VERTICAL
            textSize = 15f
            setPadding(dp(16), dp(12), dp(16), dp(12))
            alpha = 0.95f
        }
        content.addView(search, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        // Home grid
        val style = IconStyle(iconPx(), prefs.showLabels, look)
        homeAdapter = IconAdapter(style, ::launch) { appMenu(it, WHERE_HOME) }
        homeGrid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, prefs.columns)
            adapter = homeAdapter
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(0, dp(12), 0, dp(12))
        }
        content.addView(homeGrid, LinearLayout.LayoutParams(-1, 0, 1f))

        // Swipe hint
        val hint = TextView(this).apply {
            text = "︿  swipe up for all apps"
            textSize = 12f
            setTextColor(look.text)
            alpha = 0.7f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(6))
            setOnClickListener { openDrawer(false) }
        }
        content.addView(hint, LinearLayout.LayoutParams(-1, -2))

        // Dock
        dockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = rounded(look.card, dp(26).toFloat())
        }
        content.addView(dockRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })

        root.addView(content, FrameLayout.LayoutParams(-1, -1))

        // Sticker layer sits above the home screen
        stickerLayer = FrameLayout(this)
        root.addView(stickerLayer, FrameLayout.LayoutParams(-1, -1))
        renderStickers()

        // App drawer
        val drawerInner = buildDrawer(style)
        drawer = FrameLayout(this).apply {
            setBackgroundColor(look.drawerBg)
            visibility = View.GONE
            isClickable = true
            addView(drawerInner, FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            content.setPadding(dp(16), bars.top, dp(16), bars.bottom + dp(6))
            drawerInner.setPadding(dp(16), bars.top + dp(12), dp(16), max(bars.bottom, ime.bottom))
            insets
        }
        return root
    }

    private fun buildDrawer(style: IconStyle): LinearLayout {
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchInput = EditText(this).apply {
            hint = "🔍  Search apps, contacts, web"
            setHintTextColor((look.text and 0x00FFFFFF) or 0x99000000.toInt())
            setTextColor(look.text)
            textSize = 16f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = rounded(look.card, dp(20).toFloat())
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filter(s?.toString() ?: "")
            })
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    val q = text.toString().trim()
                    val first = drawerAdapter.items.firstOrNull()
                    if (first != null && q.isNotEmpty()) launch(first) else if (q.isNotEmpty()) webSearch(q)
                    true
                } else false
            }
        }
        inner.addView(searchInput, LinearLayout.LayoutParams(-1, -2))

        contactsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        inner.addView(contactsBox, LinearLayout.LayoutParams(-1, -2))

        webRow = row("") { webSearch(searchInput.text.toString().trim()) }.apply { visibility = View.GONE }
        inner.addView(webRow)

        drawerAdapter = IconAdapter(style, ::launch) { appMenu(it, WHERE_DRAWER) }
        drawerList = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, prefs.columns)
            adapter = drawerAdapter
            clipToPadding = false
            setPadding(0, dp(10), 0, dp(10))
        }
        inner.addView(drawerList, LinearLayout.LayoutParams(-1, 0, 1f))
        return inner
    }

    // ---------- apps ----------

    private fun reloadApps() {
        io.execute {
            val apps = AppRepo.load(this)
            main.post {
                if (isDestroyed) return@post
                allApps = apps
                firstRunSetup()
                renderHome()
                renderDock()
                filter(searchInput.text.toString())
            }
        }
    }

    private fun appFor(key: String) = allApps.firstOrNull { it.key == key }

    private fun firstRunSetup() {
        if (prefs.initialized || allApps.isEmpty()) return
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        val dock = intents.mapNotNull { i ->
            packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.mapNotNull { pkg -> allApps.firstOrNull { it.pkg == pkg }?.key }.distinct().take(5)
        prefs.dockApps = dock
        prefs.homeApps = allApps.map { it.key }.filter { it !in dock }.take(8)
        prefs.initialized = true
    }

    private fun renderHome() {
        homeAdapter.items = prefs.homeApps.mapNotNull { appFor(it) }
    }

    private fun renderDock() {
        dockRow.removeAllViews()
        val apps = prefs.dockApps.mapNotNull { appFor(it) }
        if (apps.isEmpty()) {
            dockRow.addView(TextView(this).apply {
                text = "Long-press an app in the drawer to add it to the dock"
                textSize = 12f
                setTextColor(look.text)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(14), dp(8), dp(14))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        val style = IconStyle(iconPx(), false, look)
        for (app in apps) {
            val (v, img, _) = IconViews.make(this, style)
            img.setImageDrawable(app.icon)
            v.contentDescription = app.label
            v.setOnClickListener { launch(app) }
            v.setOnLongClickListener { appMenu(app, WHERE_DOCK); true }
            dockRow.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun launch(app: AppInfo) {
        try {
            startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(app.pkg, app.cls))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            )
        } catch (e: Exception) {
            toast("Can't open ${app.label}")
        }
    }

    private fun appMenu(app: AppInfo, where: Int) {
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        when (where) {
            WHERE_DRAWER -> {
                if (app.key !in prefs.homeApps) opts += opt("🏠  Add to home screen") {
                    prefs.homeApps = prefs.homeApps + app.key; renderHome(); toast("Added to home ✨")
                }
                if (app.key !in prefs.dockApps) opts += opt("⬇️  Add to dock") { addToDock(app) }
                opts += opt("🧸  Turn into a sticker") { closeDrawer(); pickSticker { type -> placeSticker(type, app.key, false, app.label) } }
            }
            WHERE_HOME -> {
                opts += opt("⬆️  Move to first spot") {
                    prefs.homeApps = listOf(app.key) + prefs.homeApps.filter { it != app.key }; renderHome()
                }
                opts += opt("⬇️  Move to dock") {
                    if (addToDock(app)) { prefs.homeApps = prefs.homeApps - app.key; renderHome() }
                }
                opts += opt("🧸  Turn into a sticker") { pickSticker { type -> placeSticker(type, app.key, false, app.label) } }
                opts += opt("✖️  Remove from home") { prefs.homeApps = prefs.homeApps - app.key; renderHome() }
            }
            WHERE_DOCK -> {
                opts += opt("✖️  Remove from dock") { prefs.dockApps = prefs.dockApps - app.key; renderDock() }
            }
        }
        opts += opt("ℹ️  App info") {
            safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
        }
        opts += opt("🗑  Uninstall") { safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))) }

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(opts.map { it.first }.toTypedArray()) { _, i -> opts[i].second() }
            .show()
    }

    private fun addToDock(app: AppInfo): Boolean {
        val dock = prefs.dockApps
        if (app.key in dock) return true
        if (dock.size >= 5) {
            toast("The dock is full (5 apps). Remove one first.")
            return false
        }
        prefs.dockApps = dock + app.key
        renderDock()
        return true
    }

    // ---------- drawer + search ----------

    private fun openDrawer(focus: Boolean) {
        if (drawerOpen) return
        drawerOpen = true
        drawer.animate().cancel()
        drawer.visibility = View.VISIBLE
        drawer.translationY = resources.displayMetrics.heightPixels * 0.25f
        drawer.alpha = 0f
        drawer.animate().translationY(0f).alpha(1f).setDuration(220).start()
        drawerList.scrollToPosition(0)
        if (focus) {
            searchInput.requestFocus()
            main.postDelayed({
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
            }, 150)
        }
    }

    private fun closeDrawer(animate: Boolean = true) {
        if (!drawerOpen) return
        drawerOpen = false
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
        searchInput.setText("")
        if (animate) {
            drawer.animate().translationY(resources.displayMetrics.heightPixels * 0.25f).alpha(0f).setDuration(180)
                .withEndAction { if (!drawerOpen) drawer.visibility = View.GONE }.start()
        } else {
            drawer.animate().cancel()
            drawer.visibility = View.GONE
        }
    }

    private fun filter(q: String) {
        val query = q.trim()
        drawerAdapter.items = if (query.isEmpty()) allApps else allApps.filter { it.label.contains(query, ignoreCase = true) }
        contactsBox.removeAllViews()
        if (query.isEmpty()) {
            webRow.visibility = View.GONE
            return
        }
        webRow.visibility = View.VISIBLE
        webRow.text = "🌐  Search the web for “$query”"
        val granted = checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            for ((id, name) in searchContacts(query)) {
                contactsBox.addView(row("👤  $name") {
                    safeStart(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)))
                })
            }
        } else if (!prefs.contactsDeclined) {
            contactsBox.addView(row("👥  Tap to also search your contacts") {
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
            })
        }
    }

    private fun searchContacts(q: String): List<Pair<Long, String>> {
        val out = mutableListOf<Pair<Long, String>>()
        try {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ?",
                arrayOf("%$q%"),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { c ->
                while (c.moveToNext() && out.size < 4) out += c.getLong(0) to (c.getString(1) ?: "")
            }
        } catch (_: Exception) { }
        return out
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTACTS) {
            if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) prefs.contactsDeclined = true
            filter(searchInput.text.toString())
        }
    }

    private fun webSearch(q: String) {
        if (q.isEmpty()) return
        val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)
        if (!safeStart(i)) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
    }

    // ---------- tools ----------

    private fun showBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        batteryText.text = if (charging) "⚡ $pct%\nCharging" else "🔋 $pct%\n${"%.0f".format(temp)}°C"
    }

    private fun memInfo(): ActivityManager.MemoryInfo {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        return ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    }

    private fun updateRam() {
        val m = memInfo()
        val used = if (m.totalMem > 0) ((m.totalMem - m.availMem) * 100 / m.totalMem).toInt() else 0
        ramText.text = "🚀 Boost\nRAM $used%"
    }

    private fun boost() {
        val before = memInfo().availMem
        val pkgs = allApps.map { it.pkg }.distinct().filter { it != packageName }
        ramText.text = "🚀 Boosting…"
        io.execute {
            val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            for (p in pkgs) try { am.killBackgroundProcesses(p) } catch (_: Exception) { }
            main.postDelayed({
                val freed = max(0L, memInfo().availMem - before) / (1024 * 1024)
                toast(if (freed > 0) "Freed $freed MB ✨" else "Already running smoothly ✨")
                updateRam()
            }, 700)
        }
    }

    // ---------- stickers ----------

    private val stickerListener = object : StickerView.Listener {
        override fun onTap(s: Sticker) {
            if (s.target.isEmpty()) return
            if (s.isUrl) {
                safeStart(Intent(Intent.ACTION_VIEW, Uri.parse(s.target)))
                return
            }
            val app = appFor(s.target)
            if (app != null) launch(app) else toast("That app isn't installed anymore")
        }

        override fun onLongPress(s: Sticker) = stickerMenu(s)
        override fun onDragState(dragging: Boolean) { stickerDragging = dragging }
        override fun onMoved(s: Sticker) = saveStickers()
    }

    private fun renderStickers() {
        stickerLayer.removeAllViews()
        stickers.forEach { addStickerView(it) }
    }

    private fun addStickerView(s: Sticker) {
        val v = StickerView(this, s, stickerListener)
        stickerLayer.addView(v, FrameLayout.LayoutParams(dp(s.sizeDp), dp(s.sizeDp)))
        v.x = s.x
        v.y = s.y
    }

    private fun saveStickers() {
        prefs.stickers = stickers.toList()
    }

    private fun pickSticker(onPick: (Int) -> Unit) {
        val grid = GridLayout(this).apply {
            columnCount = 4
            setPadding(dp(12), dp(12), dp(12), dp(4))
        }
        var dialog: AlertDialog? = null
        CharacterArt.names.forEachIndexed { type, name ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))
                addView(StickerPreview(this@MainActivity, type), LinearLayout.LayoutParams(dp(60), dp(60)))
                addView(TextView(this@MainActivity).apply { text = name; textSize = 12f; gravity = Gravity.CENTER })
                setOnClickListener { dialog?.dismiss(); onPick(type) }
            }
            grid.addView(cell)
        }
        dialog = AlertDialog.Builder(this).setTitle("Pick a sticker").setView(grid).setNegativeButton("Cancel", null).show()
    }

    private fun addStickerFlow() {
        pickSticker { type ->
            AlertDialog.Builder(this)
                .setTitle("When tapped, the sticker opens…")
                .setItems(arrayOf("📱  An app", "🌐  A website link", "🎀  Nothing (just decoration)")) { _, w ->
                    when (w) {
                        0 -> pickApp { app -> placeSticker(type, app.key, false, app.label) }
                        1 -> askUrl { url -> placeSticker(type, url, true, url) }
                        else -> placeSticker(type, "", false, CharacterArt.names[type])
                    }
                }
                .show()
        }
    }

    private fun pickApp(onPick: (AppInfo) -> Unit) {
        val apps = allApps
        AlertDialog.Builder(this)
            .setTitle("Choose an app")
            .setItems(apps.map { it.label }.toTypedArray()) { _, i -> onPick(apps[i]) }
            .show()
    }

    private fun askUrl(onUrl: (String) -> Unit) {
        val input = EditText(this).apply {
            hint = "e.g. youtube.com"
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            isSingleLine = true
        }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Website link")
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                var u = input.text.toString().trim()
                if (u.isNotEmpty()) {
                    if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
                    onUrl(u)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun placeSticker(type: Int, target: String, isUrl: Boolean, label: String) {
        val size = 88
        val s = Sticker(
            System.currentTimeMillis(), type,
            (stickerLayer.width - dp(size)) / 2f,
            stickerLayer.height * 0.42f,
            size, target, isUrl, label
        )
        stickers += s
        saveStickers()
        addStickerView(s)
        toast("Drag to move · long-press for options")
    }

    private fun stickerMenu(s: Sticker) {
        val opts = arrayOf("➕  Bigger", "➖  Smaller", "🗑  Remove sticker")
        AlertDialog.Builder(this)
            .setTitle(if (s.label.isNotEmpty()) "Sticker · ${s.label}" else "Sticker")
            .setItems(opts) { _, w ->
                when (w) {
                    0 -> s.sizeDp = (s.sizeDp + 16).coerceAtMost(200)
                    1 -> s.sizeDp = (s.sizeDp - 16).coerceAtLeast(48)
                    2 -> stickers.removeAll { it.id == s.id }
                }
                saveStickers()
                renderStickers()
            }
            .show()
    }

    // ---------- menu + settings ----------

    private fun showMenu() {
        val opts = listOf<Pair<String, () -> Unit>>(
            opt("🧸  Add a sticker") { addStickerFlow() },
            opt("🎨  Change theme (${look.name})") { pickTheme() },
            opt("▦  Columns: ${prefs.columns}") { pickColumns() },
            opt("🔍  Icon size: ${listOf("Small", "Medium", "Large")[prefs.iconSize.coerceIn(0, 2)]}") { pickIconSize() },
            opt("🏷  App names: ${if (prefs.showLabels) "shown" else "hidden"}") {
                prefs.showLabels = !prefs.showLabels; recreate()
            },
            opt("🏠  Make Cuddle my home screen") { requestDefault() },
            opt("⚙️  Phone settings") { safeStart(Intent(Settings.ACTION_SETTINGS)) },
        )
        AlertDialog.Builder(this)
            .setTitle("Cuddle Launcher")
            .setItems(opts.map { it.first }.toTypedArray()) { _, i -> opts[i].second() }
            .show()
    }

    private fun pickTheme() {
        AlertDialog.Builder(this)
            .setTitle("Theme")
            .setSingleChoiceItems(Themes.all.map { it.name }.toTypedArray(), prefs.themeIndex) { d, w ->
                prefs.themeIndex = w; d.dismiss(); recreate()
            }
            .show()
    }

    private fun pickColumns() {
        val choices = arrayOf(3, 4, 5, 6)
        AlertDialog.Builder(this)
            .setTitle("Columns")
            .setSingleChoiceItems(choices.map { "$it columns" }.toTypedArray(), choices.indexOf(prefs.columns)) { d, w ->
                prefs.columns = choices[w]; d.dismiss(); recreate()
            }
            .show()
    }

    private fun pickIconSize() {
        AlertDialog.Builder(this)
            .setTitle("Icon size")
            .setSingleChoiceItems(arrayOf("Small", "Medium", "Large"), prefs.iconSize) { d, w ->
                prefs.iconSize = w; d.dismiss(); recreate()
            }
            .show()
    }

    private fun isDefaultLauncher(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    }

    private fun maybeAskDefault() {
        if (isFinishing || prefs.askedDefault || isDefaultLauncher()) return
        prefs.askedDefault = true
        AlertDialog.Builder(this)
            .setTitle("Make Cuddle your home screen?")
            .setMessage("Then the Home button will bring you here.")
            .setPositiveButton("Yes") { _, _ -> requestDefault() }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun requestDefault() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                try {
                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    return
                } catch (_: Exception) { }
            }
        }
        if (!safeStart(Intent(Settings.ACTION_HOME_SETTINGS))) safeStart(Intent(Settings.ACTION_SETTINGS))
    }

    // ---------- helpers ----------

    private fun safeStart(i: Intent): Boolean = try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: Exception) {
        false
    }

    private fun opt(label: String, action: () -> Unit): Pair<String, () -> Unit> = label to action

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val WHERE_DRAWER = 0
        private const val WHERE_HOME = 1
        private const val WHERE_DOCK = 2
        private const val REQ_CONTACTS = 7
    }
}
