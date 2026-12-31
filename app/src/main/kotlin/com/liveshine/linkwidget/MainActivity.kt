package com.liveshine.linkwidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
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

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var urlField: EditText
    private lateinit var promptField: EditText
    private lateinit var apiKeyField: EditText
    private lateinit var modelField: EditText
    private lateinit var sizeSpinner: Spinner
    private lateinit var templateSpinner: Spinner
    private lateinit var status: TextView
    private lateinit var apiKeyStatus: TextView
    private lateinit var addWidgetButton: Button
    private lateinit var generateButton: Button
    private lateinit var imageStatus: TextView

    private var selectedImageUri: String = ""
    private var latestDesign: WidgetDesign? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(213, 241, 0)
        window.navigationBarColor = Color.rgb(8, 10, 8)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            isFillViewport = true
            setBackgroundColor(Color.rgb(216, 244, 0))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(30))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 225, 0), Color.rgb(205, 239, 0), Color.rgb(151, 224, 34))
            )
        }
        scroll.addView(root)
        setContentView(scroll)

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "✳"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(8, 10, 8))
            background = rounded(Color.WHITE, 18f)
        }
        brand.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        brandText.addView(textView("LINKWIDGET STUDIO", 13f, Color.rgb(8, 10, 8), true))
        brandText.addView(textView("AI HOME-SCREEN CREATOR", 10f, Color.rgb(46, 52, 18), false))
        brand.addView(brandText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val beta = TextView(this).apply {
            text = "BETA"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(7), dp(13), dp(7))
            background = rounded(Color.rgb(8, 10, 8), 40f)
        }
        brand.addView(beta)
        root.addView(brand)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(25), 0, dp(8))
        }
        hero.addView(textView("YOUR LINKS.\nYOUR WIDGETS.", 34f, Color.rgb(8, 10, 8), true))
        hero.addView(textView(
            "Turn any webpage into a custom card for your Android home screen.",
            14f,
            Color.rgb(38, 43, 17),
            false
        ).apply { setPadding(0, dp(8), 0, 0) })
        root.addView(hero)

        val linkCard = addCard(root, Color.WHITE, 25, 18)
        addSectionLabel(linkCard, "01  /  START WITH A LINK", Color.rgb(86, 91, 66))
        urlField = addInput(
            linkCard,
            "Webpage URL",
            "https://example.com",
            light = true
        )
        addText(linkCard, "Paste a website, playlist, article, tool or any page you want one tap away.", 12f, Color.rgb(90, 94, 75))

        val designCard = addCard(root, Color.rgb(8, 10, 8), 25, 18)
        addSectionLabel(designCard, "02  /  DESIGN YOUR CARD", Color.rgb(197, 215, 139))
        promptField = addInput(
            designCard,
            "Describe the look",
            "Example: Minimal black card, large title, bright lime button and a square image.",
            multiline = true,
            light = false
        )
        addSectionLabel(designCard, "WIDGET TEMPLATE", Color.rgb(197, 215, 139))
        templateSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "AI chooses automatically",
                    "Text card",
                    "Image showcase",
                    "Metric / statistic",
                    "Progress tracker",
                    "Scannable list",
                    "Quick actions",
                    "Clock",
                    "Calendar",
                    "Media / album cover"
                )
            )
            background = rounded(Color.rgb(35, 39, 34), 14f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        designCard.addView(templateSpinner, matchWrap().apply { topMargin = dp(4) })

        addSectionLabel(designCard, "WIDGET SIZE", Color.rgb(197, 215, 139))
        sizeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Compact  ·  2 × 1", "Square  ·  2 × 2", "Wide  ·  4 × 2")
            )
            background = rounded(Color.rgb(35, 39, 34), 14f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        designCard.addView(sizeSpinner, matchWrap().apply { topMargin = dp(4) })

        val imageButton = makeButton(
            "＋  Choose an image from phone",
            Color.rgb(35, 39, 34),
            Color.WHITE,
            15f
        ) { chooseImage() }
        designCard.addView(imageButton, matchWrap().apply { topMargin = dp(12) })
        imageStatus = textView("No local image selected. The page preview image will be used when available.", 11f, Color.rgb(187, 195, 173), false)
        imageStatus.setPadding(dp(2), dp(8), dp(2), 0)
        designCard.addView(imageStatus)

        val keyCard = addCard(root, Color.WHITE, 25, 18)
        addSectionLabel(keyCard, "03  /  GEMINI CONNECTION", Color.rgb(86, 91, 66))
        addText(keyCard, "Your key stays on this phone", 19f, Color.rgb(8, 10, 8), true)
        addText(
            keyCard,
            "Saved using AES-GCM encryption with Android Keystore. The key is not uploaded to our server or stored in the project.",
            12f,
            Color.rgb(90, 94, 75)
        ).apply { setPadding(0, dp(5), 0, dp(10)) }

        apiKeyField = addInput(
            keyCard,
            "Gemini API key",
            "Paste your Google AI Studio API key",
            light = true,
            password = true
        )
        apiKeyField.setSaveEnabled(false)

        modelField = addInput(
            keyCard,
            "Model ID",
            GeminiClient.DEFAULT_MODEL,
            light = true
        )
        modelField.setText(GeminiClient.DEFAULT_MODEL)

        apiKeyStatus = textView("", 12f, Color.rgb(48, 111, 18), true)
        apiKeyStatus.setPadding(dp(2), dp(10), dp(2), dp(8))
        keyCard.addView(apiKeyStatus)

        val keyButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val saveKeyButton = makeButton(
            "Save key securely",
            Color.rgb(216, 245, 0),
            Color.rgb(8, 10, 8),
            13f
        ) { saveApiKey() }
        keyButtons.addView(
            saveKeyButton,
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(7) }
        )
        val forgetKeyButton = makeButton(
            "Forget key",
            Color.rgb(239, 241, 231),
            Color.rgb(70, 72, 59),
            13f
        ) { forgetApiKey() }
        keyButtons.addView(
            forgetKeyButton,
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(7) }
        )
        keyCard.addView(keyButtons, matchWrap())

        val actionCard = addCard(root, Color.rgb(8, 10, 8), 25, 18)
        addSectionLabel(actionCard, "READY WHEN YOU ARE", Color.rgb(197, 215, 139))
        generateButton = makeButton(
            "✦   Generate widget with AI",
            Color.rgb(216, 245, 0),
            Color.rgb(8, 10, 8),
            16f
        ) { generateDesign() }
        actionCard.addView(generateButton, matchWrap())
        status = textView("Your widget preview and add-to-home-screen action will appear here.", 12f, Color.rgb(212, 218, 199), false)
        status.setPadding(dp(2), dp(13), dp(2), dp(8))
        actionCard.addView(status)

        addWidgetButton = makeButton(
            "＋  Add widget to home screen",
            Color.WHITE,
            Color.rgb(8, 10, 8),
            15f
        ) { pinWidget() }
        addWidgetButton.isEnabled = false
        actionCard.addView(addWidgetButton, matchWrap())

        val shortcutButton = makeButton(
            "Create a simple link shortcut",
            Color.rgb(35, 39, 34),
            Color.WHITE,
            13f
        ) { pinShortcut() }
        actionCard.addView(shortcutButton, matchWrap())

        addText(
            root,
            "AI creates a safe native widget design. Your launcher controls its final size; resize it on the home screen after adding.",
            11f,
            Color.rgb(43, 50, 17)
        ).apply { setPadding(dp(4), dp(15), dp(4), 0) }

        latestDesign = WidgetPreferences.getLatest(this)
        if (latestDesign != null) {
            addWidgetButton.isEnabled = true
            status.text = "Saved design ready: " + (latestDesign?.title ?: "Your widget")
        }
        updateApiKeyStatus()
    }

    private fun addCard(parent: LinearLayout, color: Int, radiusDp: Int, paddingDp: Int): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(paddingDp), dp(paddingDp), dp(paddingDp), dp(paddingDp))
            background = rounded(color, radiusDp.toFloat())
        }
        parent.addView(
            card,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(15) }
        )
        return card
    }

    private fun addSectionLabel(parent: LinearLayout, value: String, color: Int) {
        val label = textView(value, 10f, color, true)
        label.setPadding(0, 0, 0, dp(10))
        parent.addView(label)
    }

    private fun addText(parent: LinearLayout, value: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val view = textView(value, size, color, bold)
        parent.addView(view)
        return view
    }

    private fun textView(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun addInput(
        parent: LinearLayout,
        label: String,
        hint: String,
        multiline: Boolean = false,
        light: Boolean,
        password: Boolean = false
    ): EditText {
        val labelView = textView(label, 12f, if (light) Color.rgb(50, 54, 39) else Color.rgb(225, 231, 212), true)
        labelView.setPadding(dp(1), dp(10), 0, dp(6))
        parent.addView(labelView)

        val field = EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(if (light) Color.rgb(8, 10, 8) else Color.WHITE)
            setHintTextColor(if (light) Color.rgb(137, 141, 124) else Color.rgb(153, 160, 143))
            setPadding(dp(13), dp(11), dp(13), dp(11))
            background = rounded(
                if (light) Color.rgb(242, 244, 235) else Color.rgb(35, 39, 34),
                14f
            )
            if (multiline) {
                minLines = 3
                maxLines = 5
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
        parent.addView(field, matchWrap().apply { topMargin = 0 })
        return field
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
        background = rounded(backgroundColor, 40f)
        minHeight = dp(46)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun saveApiKey() {
        val key = apiKeyField.text.toString().trim()
        if (key.isBlank()) {
            Toast.makeText(this, "Paste your API key first.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ApiKeyVault.save(this, key)
            apiKeyField.text.clear()
            updateApiKeyStatus()
            Toast.makeText(this, "API key encrypted and saved on this phone.", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not save the key.", Toast.LENGTH_LONG).show()
        }
    }

    private fun forgetApiKey() {
        try {
            ApiKeyVault.clear(this)
            apiKeyField.text.clear()
            updateApiKeyStatus()
            Toast.makeText(this, "Saved API key removed from this phone.", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not remove the key.", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateApiKeyStatus() {
        apiKeyStatus.text = if (ApiKeyVault.hasSavedKey(this)) {
            "●  API key saved securely on this phone"
        } else {
            "○  No saved API key"
        }
    }

    private fun chooseImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, REQUEST_IMAGE)
    }

    @Deprecated("Use the document picker result API when refactoring the UI.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Some document providers grant access only for the current session.
            }
            selectedImageUri = uri.toString()
            imageStatus.text = "Image selected. It will appear on the widget when supported."
            Toast.makeText(this, "Image selected", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generateDesign() {
        val url = normalizeUrl(urlField.text.toString().trim())
        val typedKey = apiKeyField.text.toString().trim()
        val key = try {
            if (typedKey.isNotBlank()) {
                ApiKeyVault.save(this, typedKey)
                apiKeyField.text.clear()
                updateApiKeyStatus()
                typedKey
            } else {
                ApiKeyVault.read(this).orEmpty()
            }
        } catch (error: Exception) {
            status.text = error.message ?: "Could not read the saved API key."
            return
        }
        val model = modelField.text.toString().trim().ifBlank { GeminiClient.DEFAULT_MODEL }
        val imageUri = selectedImageUri
        val instruction = promptField.text.toString().trim().ifBlank {
            "Create a clean dark card with a readable title, preview image and bright lime action button."
        }
        val size = when (sizeSpinner.selectedItemPosition) {
            1 -> "square"
            2 -> "wide"
            else -> "compact"
        }

        val template = when (templateSpinner.selectedItemPosition) {
            1 -> "text"
            2 -> "image"
            3 -> "metric"
            4 -> "progress"
            5 -> "list"
            6 -> "actions"
            7 -> "clock"
            8 -> "calendar"
            9 -> "media"
            else -> "auto"
        }

        if (!isValidWebUrl(url)) {
            status.text = "Enter a valid HTTP or HTTPS link."
            return
        }
        if (key.isBlank()) {
            status.text = "Save your Gemini API key in the connection panel first."
            return
        }

        generateButton.isEnabled = false
        addWidgetButton.isEnabled = false
        status.text = "Reading the webpage, then asking Gemini to design your widget…"

        executor.execute {
            try {
                val metadata = try {
                    LinkReader.read(url)
                } catch (_: Exception) {
                    val fallback = try {
                        URL(url).host.removePrefix("www.")
                    } catch (_: Exception) {
                        url
                    }
                    LinkMetadata(url, fallback, "", "")
                }

                val design = GeminiClient.generate(
                    apiKey = key,
                    model = model,
                    instruction = instruction,
                    metadata = metadata,
                    imageUri = imageUri,
                    sizePreset = size,
                    templateHint = template,
                    onRetry = { message -> runOnUiThread { status.text = message } }
                )
                WidgetPreferences.saveLatest(this, design)
                runOnUiThread {
                    latestDesign = design
                    status.text = "Widget design ready: " + design.title + "\nAdd it to your home screen below."
                    addWidgetButton.isEnabled = true
                    generateButton.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Could not generate the widget: " +
                        (error.message ?: "Unknown error")
                    generateButton.isEnabled = true
                    addWidgetButton.isEnabled = latestDesign != null
                }
            }
        }
    }

    private fun normalizeUrl(raw: String): String {
        if (raw.isBlank()) return ""
        return if (raw.startsWith("https://", true) || raw.startsWith("http://", true)) {
            raw
        } else {
            "https://$raw"
        }
    }

    private fun isValidWebUrl(value: String): Boolean {
        return try {
            val parsed = Uri.parse(value)
            (parsed.scheme == "https" || parsed.scheme == "http") &&
                !parsed.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun pinWidget() {
        val design = latestDesign ?: WidgetPreferences.getLatest(this)
        if (design == null) {
            status.text = "Generate a widget design first."
            return
        }
        WidgetPreferences.saveLatest(this, design)
        val manager = AppWidgetManager.getInstance(this)
        if (android.os.Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
            val accepted = manager.requestPinAppWidget(
                ComponentName(this, GlanceWidgetReceiver::class.java),
                null,
                null
            )
            status.text = if (accepted) {
                "Confirm the widget pin request in your launcher."
            } else {
                "Open your launcher's Widgets list and choose LinkWidget Studio."
            }
        } else {
            status.text = "Long-press the home screen, open Widgets and choose LinkWidget Studio."
        }
    }

    private fun pinShortcut() {
        val typedUrl = normalizeUrl(urlField.text.toString().trim())
        val design = latestDesign?.takeIf { it.url == typedUrl }
        val url = design?.url ?: typedUrl
        if (!isValidWebUrl(url)) {
            status.text = "Paste a valid link first."
            return
        }

        try {
            val shortcutManager = getSystemService(ShortcutManager::class.java)
            if (!shortcutManager.isRequestPinShortcutSupported) {
                status.text = "Your launcher does not support pinned shortcuts."
                return
            }

            val fallbackTitle = try {
                URL(url).host.removePrefix("www.")
            } catch (_: Exception) {
                "Open link"
            }
            val title = design?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val icon = design?.let { selectedShortcutIcon(it) }
                ?: Icon.createWithResource(this, R.drawable.ic_link)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            val info = ShortcutInfo.Builder(this, "link_" + url.hashCode())
                .setShortLabel(title.take(25).ifBlank { "Open link" })
                .setLongLabel(title.take(60))
                .setIntent(intent)
                .setIcon(icon)
                .build()

            val requested = shortcutManager.requestPinShortcut(info, null)
            status.text = if (requested) {
                "Shortcut pin request sent. Confirm it in your launcher."
            } else {
                "The launcher could not pin this shortcut."
            }
        } catch (error: Exception) {
            status.text = "Could not create shortcut: " + (error.message ?: "Unknown error")
        }
    }

    private fun selectedShortcutIcon(design: WidgetDesign): Icon {
        if (design.imageUri.isNotBlank()) {
            try {
                contentResolver.openInputStream(Uri.parse(design.imageUri))?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) return Icon.createWithAdaptiveBitmap(bitmap)
                }
            } catch (_: Exception) {
                // Fall back to the app icon if the chosen image is unavailable.
            }
        }
        return Icon.createWithResource(this, R.drawable.ic_link)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_IMAGE = 4201
    }
}
