package com.liveshine.linkwidget

import android.app.Activity
import android.app.DownloadManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.net.URL
import java.util.concurrent.Executors

private data class ModelOption(val label: String, val id: String) {
    override fun toString(): String = label
}

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val updatePollHandler = Handler(Looper.getMainLooper())
    private val updatePollTask = object : Runnable {
        override fun run() {
            checkForUpdates()
            updatePollHandler.postDelayed(this, UPDATE_POLL_INTERVAL_MS)
        }
    }

    private lateinit var body: LinearLayout
    private lateinit var bodyScroll: ScrollView
    private lateinit var urlField: EditText
    private lateinit var promptField: EditText
    private lateinit var apiKeyField: EditText
    private lateinit var modelSpinner: Spinner
    private lateinit var sizeSpinner: Spinner
    private lateinit var status: TextView
    private lateinit var apiKeyStatus: TextView
    private lateinit var addWidgetButton: Button
    private lateinit var generateButton: Button
    private lateinit var imageButton: Button

    private var selectedImageUri = ""
    private var availableUpdate: AppUpdate? = null
    private var updateCard: View? = null
    private var updateCheckRunning = false
    private var pendingUpdateInstallId: Long? = null
    private var selectedTemplate = "auto"
    private var latestDesign: WidgetDesign? = null
    private var draftUrl = ""
    private var draftPrompt = ""
    private var currentTab = TAB_START
    private val templateTiles = LinkedHashMap<String, LinearLayout>()

    private val models = listOf(
        ModelOption("Gemini 3.5 Flash-Lite · Fast · Recommended", "gemini-3.5-flash-lite"),
        ModelOption("Gemini 3.8 Flash · Advanced", "gemini-3.8-flash"),
        ModelOption("Gemini 4 Hydrogen · Latest", "gemini-4-hydrogen")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 9, 8)
        window.navigationBarColor = Color.rgb(8, 9, 8)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C_BLACK)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            setBackgroundColor(C_BLACK)
        }
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "✳"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(C_BLACK)
            background = rounded(C_LIME, 18)
        }
        brandRow.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        brand.addView(text("WIDGET STUDIO", 15f, Color.WHITE, true))
        brand.addView(text("CREATE  ·  COLLECT  ·  PIN", 9f, C_MUTED, true))
        brandRow.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val keyBadge = TextView(this).apply {
            text = "●  " + if (ApiKeyVault.hasSavedKey(this@MainActivity)) "READY" else "SETUP"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (ApiKeyVault.hasSavedKey(this@MainActivity)) C_LIME else Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(C_DARK_CARD, 30)
        }
        brandRow.addView(keyBadge)
        header.addView(brandRow)

        root.addView(header)

        bodyScroll = ScrollView(this).apply {
            clipToPadding = false
            isFillViewport = true
            setBackgroundColor(C_BLACK)
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(17), dp(16), dp(22))
            setBackgroundColor(C_BLACK)
        }
        bodyScroll.addView(body)
        root.addView(bodyScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        root.addView(createBottomNavigation(), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(76)
        ))
        setContentView(root)

        latestDesign = WidgetPreferences.getLatest(this)
        showStart()
    }

    override fun onResume() {
        super.onResume()
        val pendingInstall = pendingUpdateInstallId
        if (pendingInstall != null && canInstallUnknownApps()) {
            pendingUpdateInstallId = null
            openDownloadedUpdate(pendingInstall)
        }
        updatePollHandler.removeCallbacks(updatePollTask)
        updatePollHandler.post(updatePollTask)
    }

    override fun onPause() {
        updatePollHandler.removeCallbacks(updatePollTask)
        super.onPause()
    }

    private fun checkForUpdates() {
        if (updateCheckRunning || isFinishing) return
        updateCheckRunning = true
        executor.execute {
            val update = try {
                AppUpdateChecker.findUpdate(this)
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                updateCheckRunning = false
                availableUpdate = update
                if (::body.isInitialized && currentTab == TAB_START) {
                    renderUpdateCard(update)
                }
            }
        }
    }

    private fun renderUpdateCard(update: AppUpdate?) {
        updateCard?.let { body.removeView(it) }
        updateCard = null
        if (update == null || currentTab != TAB_START) return

        val card = addCard(body, C_PANEL, 22, 15)
        body.removeView(card)
        body.addView(card, 0)
        card.addView(text("UPDATE AVAILABLE", 9f, C_LIME, true))
        card.addView(text("Widget Studio  ${update.versionName}", 17f, Color.WHITE, true).apply {
            setPadding(0, dp(5), 0, dp(9))
        })
        card.addView(makeButton("↓  Update now", C_LIME, C_BLACK, 14f) {
            downloadUpdate(update)
        }, matchWidth())
        updateCard = card
    }

    private fun downloadUpdate(update: AppUpdate) {
        try {
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(update.downloadUrl))
                .setTitle("Widget Studio update")
                .setDescription("Downloading version ${update.versionName}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(
                    this,
                    Environment.DIRECTORY_DOWNLOADS,
                    "widget-studio-${update.versionCode}.apk"
                )
            val downloadId = manager.enqueue(request)
            Toast.makeText(this, "Downloading Widget Studio update…", Toast.LENGTH_SHORT).show()

            executor.execute {
                var completed = false
                var failureReason = 0
                for (attempt in 0 until 240) {
                    var state = -1
                    var reason = 0
                    manager.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        }
                    }
                    if (state == DownloadManager.STATUS_SUCCESSFUL) {
                        completed = true
                        break
                    }
                    if (state == DownloadManager.STATUS_FAILED) {
                        failureReason = reason
                        break
                    }
                    try {
                        Thread.sleep(500)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
                runOnUiThread {
                    if (completed) {
                        pendingUpdateInstallId = downloadId
                        openDownloadedUpdate(downloadId)
                    } else {
                        val detail = if (failureReason != 0) " (code $failureReason)" else ""
                        Toast.makeText(this, "Update download failed$detail. Try again.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not download update.", Toast.LENGTH_LONG).show()
        }
    }

    private fun canInstallUnknownApps(): Boolean =
        android.os.Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()

    private fun openDownloadedUpdate(downloadId: Long) {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val apkUri = manager.getUriForDownloadedFile(downloadId)
        if (apkUri == null) {
            pendingUpdateInstallId = null
            Toast.makeText(this, "Downloaded APK could not be opened. Download it again.", Toast.LENGTH_LONG).show()
            return
        }

        if (!canInstallUnknownApps()) {
            pendingUpdateInstallId = downloadId
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            startActivity(settingsIntent)
            Toast.makeText(this, "Allow Widget Studio to install updates, then return here.", Toast.LENGTH_LONG).show()
            return
        }

        pendingUpdateInstallId = null
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(installIntent)
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not open Android installer.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showStart() {
        captureDraft()
        currentTab = TAB_START
        body.removeAllViews()
        templateTiles.clear()

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(text("Create a widget", 25f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(text("✦ AI", 12f, C_BLACK, true))
        body.addView(heading)
        body.addView(text("START", 10f, C_MUTED, true).apply {
            setPadding(dp(2), dp(5), 0, dp(9))
        })

        val createCard = addCard(body, C_PANEL, 23, 17)
        fieldLabel(createCard, "LINK")
        urlField = input(createCard, "Paste a URL or leave blank for a standalone widget", false)
        urlField.setText(draftUrl)
        fieldLabel(createCard, "WIDGET IDEA")
        promptField = input(createCard, "Study tracker, countdown, image card, quick links…", false, multiline = true)
        promptField.setText(draftPrompt)

        sectionTitle(body, "Widget inspiration", "TAP A SAMPLE TO USE ITS DESIGN")
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val templateRows = listOf(
            listOf(Triple("auto", "✦", "Smart dashboard"), Triple("progress", "◔", "Study tracker")),
            listOf(Triple("metric", "↗", "Weekly stats"), Triple("image", "▧", "Photo card")),
            listOf(Triple("list", "☷", "Daily planner"), Triple("actions", "⌘", "Quick launch")),
            listOf(Triple("clock", "◷", "Digital clock"), Triple("calendar", "▦", "Calendar")),
            listOf(Triple("media", "♫", "Now playing"), Triple("text", "T", "Quick note"))
        )
        templateRows.forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { item ->
                val tile = templateTile(item.first, item.second, item.third)
                row.addView(tile, LinearLayout.LayoutParams(0, dp(164), 1f).apply {
                    if (row.childCount == 0) marginEnd = dp(7) else marginStart = dp(7)
                })
            }
            grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(164)).apply {
                bottomMargin = dp(8)
            })
        }
        body.addView(grid)
        refreshTemplateTiles()

        sectionTitle(body, "Customize", "SIZE  ·  AI MODEL")
        val customize = addCard(body, C_PANEL, 22, 16)
        fieldLabel(customize, "WIDGET SIZE", light = true)
        sizeSpinner = styledSpinner(
            listOf("Compact  ·  2 × 1", "Square  ·  2 × 2", "Wide  ·  4 × 2")
        )
        customize.addView(sizeSpinner, matchWidth())
        fieldLabel(customize, "AI MODEL", light = true)
        modelSpinner = Spinner(this).apply {
            adapter = modelAdapter()
            background = rounded(C_DARK_CARD, 13)
            setPopupBackgroundDrawable(rounded(C_PANEL, 14))
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        val savedModel = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_MODEL, GeminiClient.DEFAULT_MODEL)
        val modelIndex = models.indexOfFirst { it.id == savedModel }.takeIf { it >= 0 } ?: 0
        modelSpinner.setSelection(modelIndex)
        modelSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_MODEL, models[position].id).apply()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
        customize.addView(modelSpinner, matchWidth())

        imageButton = makeButton(
            if (selectedImageUri.isBlank()) "＋  Choose image" else "✓  Image selected",
            C_DARK_CARD, Color.WHITE, 13f
        ) { chooseImage() }
        customize.addView(imageButton, matchWidth().apply { topMargin = dp(11) })

        val settingsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val saved = ApiKeyVault.hasSavedKey(this)
        settingsRow.addView(text(if (saved) "API KEY  ·  SAVED" else "API KEY  ·  NOT SET", 10f,
            if (saved) C_LIME else Color.LTGRAY, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val settingsButton = makeButton("Manage", Color.WHITE, C_BLACK, 11f) { showSettings() }
        settingsRow.addView(settingsButton, LinearLayout.LayoutParams(dp(94), dp(38)))
        customize.addView(settingsRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(13) })

        val actionCard = addCard(body, C_PANEL, 22, 16)
        generateButton = makeButton("✦   Generate widget", C_LIME, C_BLACK, 16f) {
            generateDesign()
        }
        actionCard.addView(generateButton, matchWidth())
        status = text(if (latestDesign == null) "" else "Last design: ${latestDesign?.title.orEmpty()}",
            11f, Color.LTGRAY, false).apply { setPadding(0, dp(7), 0, 0) }
        actionCard.addView(status)
        addWidgetButton = makeButton("＋  Add to home screen", Color.WHITE, C_BLACK, 14f) {
            pinWidget()
        }
        addWidgetButton.isEnabled = latestDesign != null
        addWidgetButton.alpha = if (addWidgetButton.isEnabled) 1f else 0.45f
        actionCard.addView(addWidgetButton, matchWidth().apply { topMargin = dp(10) })
        renderUpdateCard(availableUpdate)
    }

    private fun showRecent() {
        captureDraft()
        currentTab = TAB_RECENT
        body.removeAllViews()
        body.addView(text("My Recent", 25f, Color.WHITE, true))
        body.addView(text("YOUR WIDGETS", 10f, C_MUTED, true).apply {
            setPadding(dp(2), dp(5), 0, dp(13))
        })
        val recent = WidgetPreferences.getRecent(this)
        if (recent.isEmpty()) {
            val empty = addCard(body, C_PANEL, 23, 20)
            empty.addView(text("No widgets yet", 18f, Color.WHITE, true))
            empty.addView(text("Your created widgets will appear here.", 12f, C_MUTED, false))
            return
        }
        recent.chunked(2).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { design ->
                val card = recentCard(design)
                row.addView(card, LinearLayout.LayoutParams(0, dp(205), 1f).apply {
                    if (row.childCount == 0) marginEnd = dp(7) else marginStart = dp(7)
                })
            }
            if (rowItems.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, dp(205), 1f).apply { marginStart = dp(7) })
            body.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(205)).apply {
                bottomMargin = dp(10)
            })
        }
    }

    private fun showSettings() {
        captureDraft()
        currentTab = TAB_SETTINGS
        body.removeAllViews()
        body.addView(text("Settings", 25f, Color.WHITE, true))
        body.addView(text("CONNECTION", 10f, C_MUTED, true).apply {
            setPadding(dp(2), dp(5), 0, dp(13))
        })
        val keyCard = addCard(body, C_PANEL, 23, 18)
        keyCard.addView(text("Gemini API key", 17f, Color.WHITE, true))
        fieldLabel(keyCard, "API KEY")
        apiKeyField = input(keyCard, "Paste your Google AI Studio key", false, password = true)
        apiKeyField.setSaveEnabled(false)
        apiKeyStatus = text(if (ApiKeyVault.hasSavedKey(this)) "●  Saved on this phone" else "○  No saved key",
            11f, C_LIME, true).apply { setPadding(0, dp(8), 0, dp(8)) }
        keyCard.addView(apiKeyStatus)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(makeButton("Save key", C_LIME, C_BLACK, 13f) { saveApiKey() },
            LinearLayout.LayoutParams(0, dp(47), 1f).apply { marginEnd = dp(5) })
        buttons.addView(makeButton("Forget", C_DARK_CARD, Color.WHITE, 13f) { forgetApiKey() },
            LinearLayout.LayoutParams(0, dp(47), 1f).apply { marginStart = dp(5) })
        keyCard.addView(buttons)

        val modelCard = addCard(body, C_PANEL, 23, 18)
        modelCard.addView(text("AI model", 17f, Color.WHITE, true))
        modelCard.addView(text("Gemini free-tier models", 11f, Color.LTGRAY, false).apply {
            setPadding(0, dp(4), 0, dp(9))
        })
        val settingsModelSpinner = Spinner(this).apply {
            adapter = modelAdapter()
            background = rounded(C_DARK_CARD, 13)
            setPopupBackgroundDrawable(rounded(C_PANEL, 14))
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        val savedModel = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_MODEL, GeminiClient.DEFAULT_MODEL)
        settingsModelSpinner.setSelection(models.indexOfFirst { it.id == savedModel }.coerceAtLeast(0))
        settingsModelSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_MODEL, models[position].id).apply()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
        modelCard.addView(settingsModelSpinner, matchWidth())
    }

    private fun createBottomNavigation(): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundColor(C_BLACK)
            background = rounded(C_BLACK, 0)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(C_PANEL, 32)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        bar.addView(navItem("⌂", "Start") { showStart() },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        bar.addView(navItem("▦", "Recent") { showRecent() },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        bar.addView(navItem("⚙", "Settings") { showSettings() },
            LinearLayout.LayoutParams(0, dp(52), 1f))
        wrap.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(60)
        ))
        return wrap
    }

    private fun navItem(icon: String, label: String, action: () -> Unit): View {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        item.addView(text(icon, 20f, Color.LTGRAY, false).apply { gravity = Gravity.CENTER })
        item.addView(text(label, 9f, Color.LTGRAY, false).apply { gravity = Gravity.CENTER })
        return item
    }

    private fun recentCard(design: WidgetDesign): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = rounded(C_PANEL, 25)
            isClickable = true
            isFocusable = true
            setOnClickListener { useRecent(design) }
        }
        card.addView(text(design.kind.uppercase(), 9f, C_LIME, true))
        card.addView(text(design.title, 18f, Color.WHITE, true).apply {
            setPadding(0, dp(9), 0, dp(3))
            maxLines = 2
        })
        card.addView(text(design.subtitle.ifBlank { design.url }, 10f, Color.LTGRAY, false).apply {
            maxLines = 3
            setPadding(0, dp(3), 0, dp(8))
        })
        val preview = TextView(this).apply {
            text = when (design.kind) {
                "image", "media" -> "▧"
                "metric" -> design.metricValue.ifBlank { "↗" }
                "progress" -> "${design.progressPercent}%"
                "clock" -> "◷"
                "calendar" -> "▦"
                "list" -> "☷"
                "actions" -> "⌘"
                else -> "✦"
            }
            textSize = 29f
            gravity = Gravity.CENTER
            setTextColor(C_LIME)
            background = rounded(Color.rgb(29, 32, 29), 17)
        }
        card.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)))
        card.addView(text("USE WIDGET  ↗", 9f, C_LIME, true).apply {
            setPadding(0, dp(10), 0, 0)
        })
        return card
    }

    private fun useRecent(design: WidgetDesign) {
        latestDesign = design
        draftUrl = design.url
        draftPrompt = "Recreate this widget design"
        WidgetPreferences.saveLatest(this, design)
        showStart()
        status.text = "Selected: ${design.title}"
        addWidgetButton.isEnabled = true
        addWidgetButton.alpha = 1f
    }

    private fun templateTile(kind: String, icon: String, label: String): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(9), dp(9), dp(9), dp(8))
            isClickable = true
            isFocusable = true
            background = templateTileBackground(kind == selectedTemplate)
            setOnClickListener {
                selectedTemplate = kind
                if (::promptField.isInitialized) promptField.setText(inspirationPrompt(kind))
                if (::sizeSpinner.isInitialized) sizeSpinner.setSelection(recommendedSize(kind))
                refreshTemplateTiles()
            }
        }
        val preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(Color.rgb(30, 33, 30), 13)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(text(icon, 12f, C_LIME, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(text("PREVIEW", 8f, C_MUTED, true))
        preview.addView(top)
        addTemplateSample(preview, kind)
        tile.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(106)
        ))
        tile.addView(text(label, 12f, Color.WHITE, true).apply {
            setPadding(dp(2), dp(6), 0, 0)
            maxLines = 1
        })
        tile.addView(text(recommendedFootprint(kind), 9f, C_LIME, true).apply {
            setPadding(dp(2), dp(2), 0, 0)
        })
        tile.addView(text("USE THIS IDEA  ↗", 8f, C_MUTED, true).apply {
            setPadding(dp(2), dp(3), 0, 0)
        })
        templateTiles[kind] = tile
        return tile
    }

    private fun recommendedSize(kind: String): Int = when (kind) {
        "image", "media", "calendar", "list", "progress" -> 1
        "actions" -> 2
        else -> 0
    }

    private fun recommendedFootprint(kind: String): String = when (kind) {
        "image", "media", "calendar", "list", "progress" -> "2 × 2  ·  SQUARE"
        "actions" -> "4 × 2  ·  WIDE"
        else -> "2 × 1  ·  COMPACT"
    }

    private fun inspirationPrompt(kind: String): String = when (kind) {
        "auto" -> "Design a premium personal dashboard with one clear headline, a useful metric, a progress summary and compact secondary information. Use placeholders for missing data; never invent personal statistics."
        "progress" -> "Design a polished study tracker with a prominent progress ring or bar, subject label, current milestone and next step. Use placeholder values until I provide my real progress."
        "metric" -> "Design a high-quality weekly statistics widget with one oversized metric, a small comparison label and a seven-day mini bar chart. Use placeholders rather than invented numbers."
        "image" -> "Design an image-led widget with a large photo area, refined title overlay and a small caption. Use the image I select and do not invent image URLs."
        "list" -> "Design a daily planner widget with three task rows, clear completion states, compact separators and a small date heading. Use editable placeholder task names."
        "actions" -> "Design a wide quick-launch widget with three distinct, well-spaced action tiles and simple icons. Only use destination URLs I explicitly provide."
        "clock" -> "Design a typography-led digital clock with large device time, weekday and date. The app will provide the actual device time."
        "calendar" -> "Design a refined calendar widget with an oversized current date, weekday, month and a compact weekly strip. Use the real device date and no invented agenda items."
        "media" -> "Design a premium music artwork card with square cover art, track title, artist and a subtle progress motif. This widget opens its source and must not claim to control playback."
        else -> "Design a beautiful quick-note widget with a strong title, concise two-line note, subtle divider and one primary open action. Use placeholder text I can edit."
    }

    private fun addTemplateSample(preview: LinearLayout, kind: String) {
        fun line(value: String, size: Float = 9f, color: Int = Color.WHITE, bold: Boolean = false) {
            preview.addView(text(value, size, color, bold).apply { maxLines = 1 },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) })
        }
        fun bar(percent: Int) {
            val track = android.widget.FrameLayout(this).apply {
                background = rounded(Color.rgb(70, 75, 68), 8)
                val fill = View(this@MainActivity).apply { background = rounded(C_LIME, 8) }
                addView(fill, android.widget.FrameLayout.LayoutParams(
                    dp((160 * percent / 100).coerceAtLeast(8)), dp(6)
                ))
            }
            preview.addView(track, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
            ).apply { topMargin = dp(5) })
        }
        fun pills(labels: List<String>) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            labels.forEachIndexed { i, value ->
                row.addView(TextView(this).apply {
                    text = value
                    textSize = 7f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(C_BLACK)
                    background = rounded(C_LIME, 7)
                    setPadding(dp(5), dp(4), dp(5), dp(4))
                }, LinearLayout.LayoutParams(0, dp(21), 1f).apply {
                    if (i != labels.lastIndex) marginEnd = dp(4)
                })
            }
            preview.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(21)
            ).apply { topMargin = dp(6) })
        }
        when (kind) {
            "auto" -> {
                line("TODAY AT A GLANCE", 8f, C_LIME, true)
                line("Your personal dashboard", 14f, Color.WHITE, true)
                val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                listOf("FOCUS  --", "TASKS  --").forEach {
                    metrics.addView(text(it, 8f, C_MUTED, true),
                        LinearLayout.LayoutParams(0, dp(18), 1f))
                }
                preview.addView(metrics)
                bar(62)
            }
            "text" -> {
                line("PINNED NOTE", 8f, C_LIME, true)
                line("One thought to", 15f, Color.WHITE, true)
                line("remember today", 15f, Color.WHITE, true)
                line("Tap to open your note  ↗", 8f, C_MUTED)
            }
            "image" -> {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(this).apply {
                    text = "✦"
                    textSize = 25f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = rounded(Color.rgb(78, 91, 77), 10)
                }, LinearLayout.LayoutParams(dp(51), dp(59)))
                val copy = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(8), 0, 0, 0)
                }
                copy.addView(text("A quiet moment", 10f, Color.WHITE, true))
                copy.addView(text("Photo caption", 8f, C_MUTED, false))
                row.addView(copy)
                preview.addView(row, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(61)
                ).apply { topMargin = dp(4) })
            }
            "metric" -> {
                line("WEEKLY DISTANCE", 8f, C_MUTED, true)
                line("24.8 km", 24f, C_LIME, true)
                val bars = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.BOTTOM
                }
                listOf(13, 22, 16, 31, 25, 38, 29).forEachIndexed { i, h ->
                    bars.addView(View(this).apply {
                        background = rounded(if (i == 6) C_LIME else Color.rgb(89, 105, 82), 4)
                    }, LinearLayout.LayoutParams(0, dp(h), 1f).apply { marginEnd = dp(4) })
                }
                preview.addView(bars, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(39)
                ))
            }
            "progress" -> {
                line("CSIR-NET  ·  STUDY PLAN", 8f, C_MUTED, true)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(text("68%", 24f, C_LIME, true),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(text("SYLLABUS", 8f, Color.WHITE, true))
                preview.addView(row)
                bar(68)
                line("Real Analysis  ·  In progress", 8f, C_MUTED)
            }
            "list" -> {
                line("TODAY'S PLAN", 8f, C_LIME, true)
                listOf("✓  Real Analysis", "○  Linear Algebra", "○  PYQ practice").forEachIndexed { i, value ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(3), 0, dp(2))
                    }
                    row.addView(text(value, 9f, if (i == 0) C_LIME else Color.WHITE, true))
                    preview.addView(row)
                }
            }
            "actions" -> {
                line("YOUR SHORTCUTS", 8f, C_MUTED, true)
                pills(listOf("OPEN", "MUSIC", "NOTES"))
                line("Three quick destinations", 8f, Color.WHITE)
            }
            "clock" -> {
                line("LOCAL TIME", 8f, C_MUTED, true)
                line("09:41", 30f, C_LIME, true)
                line("WEDNESDAY  ·  31 DEC", 8f, Color.WHITE, true)
            }
            "calendar" -> {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(text("31", 31f, C_LIME, true),
                    LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT))
                val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                labels.addView(text("WEDNESDAY", 9f, Color.WHITE, true))
                labels.addView(text("DECEMBER  ·  TODAY", 8f, C_MUTED, true))
                row.addView(labels)
                preview.addView(row)
                pills(listOf("29", "30", "31", "01"))
            }
            "media" -> {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(this).apply {
                    text = "♫"
                    textSize = 25f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = rounded(Color.rgb(73, 91, 83), 10)
                }, LinearLayout.LayoutParams(dp(51), dp(60)))
                val labels = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(8), 0, 0, 0)
                }
                labels.addView(text("Midnight City", 10f, Color.WHITE, true))
                labels.addView(text("M83  ·  ALBUM", 8f, C_MUTED, true))
                labels.addView(text("◀   ▶   ●", 9f, C_LIME, true))
                row.addView(labels)
                preview.addView(row, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(62)
                ).apply { topMargin = dp(4) })
            }
        }
    }

    private fun templateTileBackground(selected: Boolean): GradientDrawable =
        rounded(if (selected) Color.rgb(30, 34, 29) else C_PANEL, 18).apply {
            setStroke(dp(1), if (selected) C_LIME else C_STROKE)
        }

    private fun refreshTemplateTiles() {
        templateTiles.forEach { (kind, tile) ->
            val selected = kind == selectedTemplate
            tile.background = templateTileBackground(selected)
            if (tile.childCount > 1 && tile.getChildAt(1) is TextView) {
                (tile.getChildAt(1) as TextView).setTextColor(Color.WHITE)
            }
            if (tile.childCount > 2 && tile.getChildAt(2) is TextView) {
                (tile.getChildAt(2) as TextView).setTextColor(C_LIME)
            }
            if (tile.childCount > 3 && tile.getChildAt(3) is TextView) {
                (tile.getChildAt(3) as TextView).setTextColor(if (selected) Color.WHITE else C_MUTED)
            }
        }
    }

    private fun sectionTitle(parent: LinearLayout, title: String, eyebrow: String) {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(14), 0, dp(10))
        }
        block.addView(text(eyebrow, 9f, C_MUTED, true))
        block.addView(text(title, 21f, Color.WHITE, true))
        parent.addView(block)
    }

    private fun addCard(parent: LinearLayout, color: Int, radius: Int, padding: Int): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
            background = rounded(color, radius)
        }
        parent.addView(card, matchWidth().apply { bottomMargin = dp(8) })
        return card
    }

    private fun fieldLabel(parent: LinearLayout, label: String, light: Boolean = false) {
        parent.addView(text(label, 9f, if (light) Color.LTGRAY else C_MUTED, true).apply {
            setPadding(dp(1), dp(8), 0, dp(5))
        })
    }

    private fun input(
        parent: LinearLayout,
        hint: String,
        light: Boolean,
        multiline: Boolean = false,
        password: Boolean = false
    ): EditText {
        val field = EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(C_MUTED)
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = rounded(C_DARK_CARD, 14)
            if (multiline) {
                minLines = 2
                maxLines = 4
                gravity = Gravity.TOP
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            } else {
                setSingleLine(true)
            }
            if (password) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
        }
        parent.addView(field, matchWidth())
        return field
    }

    private fun modelAdapter(): ArrayAdapter<ModelOption> =
        object : ArrayAdapter<ModelOption>(this, android.R.layout.simple_spinner_item, models) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    setPadding(dp(10), dp(3), dp(10), dp(3))
                }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    setBackgroundColor(C_PANEL)
                    textSize = 13f
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

    private fun styledSpinner(items: List<String>): Spinner = Spinner(this).apply {
        adapter = object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    setPadding(dp(10), dp(3), dp(10), dp(3))
                }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    setBackgroundColor(C_PANEL)
                    textSize = 13f
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        background = rounded(C_DARK_CARD, 13)
        setPopupBackgroundDrawable(rounded(C_PANEL, 14))
        setPadding(dp(8), dp(3), dp(8), dp(3))
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun makeButton(
        label: String,
        backgroundColor: Int,
        textColor: Int,
        textSize: Float,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(textColor)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = rounded(backgroundColor, 40)
        minHeight = dp(44)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun captureDraft() {
        if (::urlField.isInitialized) draftUrl = urlField.text.toString()
        if (::promptField.isInitialized) draftPrompt = promptField.text.toString()
    }

    private fun saveApiKey() {
        val key = apiKeyField.text.toString().trim()
        if (key.isBlank()) {
            Toast.makeText(this, "Enter your API key", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ApiKeyVault.save(this, key)
            apiKeyField.text.clear()
            updateApiKeyStatus()
            Toast.makeText(this, "Key saved on this phone", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not save key", Toast.LENGTH_LONG).show()
        }
    }

    private fun forgetApiKey() {
        try {
            ApiKeyVault.clear(this)
            apiKeyField.text.clear()
            updateApiKeyStatus()
            Toast.makeText(this, "Key removed", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not remove key", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateApiKeyStatus() {
        if (::apiKeyStatus.isInitialized) {
            apiKeyStatus.text = if (ApiKeyVault.hasSavedKey(this)) "●  Saved on this phone" else "○  No saved key"
        }
    }

    private fun chooseImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_IMAGE)
    }

    @Deprecated("Use the document picker result API when refactoring the UI.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            selectedImageUri = uri.toString()
            if (::imageButton.isInitialized) imageButton.text = "✓  Image selected"
        }
    }

    private fun generateDesign() {
        captureDraft()
        val url = normalizeUrl(draftUrl.trim())
        val typedKey = if (::apiKeyField.isInitialized) apiKeyField.text.toString().trim() else ""
        val key = try {
            if (typedKey.isNotBlank()) {
                ApiKeyVault.save(this, typedKey)
                apiKeyField.text.clear()
                typedKey
            } else {
                ApiKeyVault.read(this).orEmpty()
            }
        } catch (error: Exception) {
            status.text = error.message ?: "Could not read saved key"
            return
        }
        val model = (modelSpinner.selectedItem as? ModelOption)?.id ?: GeminiClient.DEFAULT_MODEL
        val instruction = draftPrompt.trim().ifBlank {
            "Create a clean, useful Android home-screen widget."
        }
        val size = when (sizeSpinner.selectedItemPosition) {
            1 -> "square"
            2 -> "wide"
            else -> "compact"
        }

        if (url.isNotBlank() && !isValidWebUrl(url)) {
            status.text = "Enter a valid web link or leave it blank."
            return
        }
        if (key.isBlank()) {
            status.text = "Add your Gemini API key in Settings."
            return
        }

        generateButton.isEnabled = false
        addWidgetButton.isEnabled = false
        status.text = "Creating…"

        executor.execute {
            try {
                val standaloneUrl = "https://example.com/"
                val metadata = if (url.isNotBlank()) {
                    try {
                        LinkReader.read(url)
                    } catch (_: Exception) {
                        val fallback = try { URL(url).host.removePrefix("www.") } catch (_: Exception) { "Your widget" }
                        LinkMetadata(url, fallback, "", "")
                    }
                } else {
                    LinkMetadata("", instruction.take(50).ifBlank { "My Widget" }, "", "")
                }

                val design = GeminiClient.generate(
                    apiKey = key,
                    model = model,
                    instruction = instruction,
                    metadata = metadata,
                    imageUri = selectedImageUri,
                    sizePreset = size,
                    templateHint = selectedTemplate,
                    onRetry = { message -> runOnUiThread { status.text = message } }
                )
                WidgetPreferences.saveLatest(this, design)
                runOnUiThread {
                    latestDesign = design
                    status.text = "Ready  ·  ${design.title}"
                    addWidgetButton.isEnabled = true
                    addWidgetButton.alpha = 1f
                    generateButton.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = error.message ?: "Could not create widget"
                    generateButton.isEnabled = true
                    addWidgetButton.isEnabled = latestDesign != null
                    addWidgetButton.alpha = if (addWidgetButton.isEnabled) 1f else 0.45f
                }
            }
        }
    }

    private fun normalizeUrl(raw: String): String {
        if (raw.isBlank()) return ""
        return if (raw.startsWith("https://", true) || raw.startsWith("http://", true)) raw else "https://$raw"
    }

    private fun isValidWebUrl(value: String): Boolean = try {
        val parsed = Uri.parse(value)
        (parsed.scheme == "https" || parsed.scheme == "http") && !parsed.host.isNullOrBlank()
    } catch (_: Exception) { false }

    private fun pinWidget() {
        val design = latestDesign ?: WidgetPreferences.getLatest(this)
        if (design == null) {
            status.text = "Create a widget first."
            return
        }
        WidgetPreferences.saveLatest(this, design)
        val manager = AppWidgetManager.getInstance(this)
        if (android.os.Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
            val accepted = manager.requestPinAppWidget(
                ComponentName(this, GlanceWidgetReceiver::class.java), null, null
            )
            status.text = if (accepted) "Confirm on your home screen" else "Choose Widget Studio in your Widgets list"
        } else {
            status.text = "Long-press home screen → Widgets → Widget Studio"
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_IMAGE = 4201
        private const val TAB_START = 0
        private const val TAB_RECENT = 1
        private const val TAB_SETTINGS = 2
        private const val PREFS = "widget_studio_settings"
        private const val KEY_MODEL = "selected_model"
        private const val UPDATE_POLL_INTERVAL_MS = 15 * 60 * 1000L

        private val C_BLACK = Color.rgb(8, 9, 8)
        private val C_DARK_CARD = Color.rgb(34, 37, 33)
        private val C_PANEL = Color.rgb(20, 22, 20)
        private val C_STROKE = Color.rgb(57, 61, 54)
        private val C_MUTED = Color.rgb(183, 191, 171)
        private val C_LIME = Color.rgb(216, 244, 0)
    }
}
