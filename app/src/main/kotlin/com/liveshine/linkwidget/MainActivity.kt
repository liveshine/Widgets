package com.liveshine.linkwidget

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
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
    private lateinit var status: TextView
    private lateinit var addWidgetButton: Button
    private lateinit var shortcutButton: Button
    private lateinit var imageStatus: TextView
    private var selectedImageUri: String = ""
    private var latestDesign: WidgetDesign? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(17, 21, 34)
        window.navigationBarColor = Color.rgb(17, 21, 34)

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
            setBackgroundColor(Color.rgb(17, 21, 34))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "LinkWidget AI"
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Turn webpages into home-screen widgets or one-tap shortcuts."
            textSize = 14f
            setTextColor(Color.rgb(190, 194, 211))
            setPadding(0, dp(5), 0, dp(18))
        })

        urlField = addInput(root, "Link URL", "https://example.com")
        promptField = addInput(
            root,
            "Describe the widget you want",
            "Example: A clean dark card, large title, image on the left and a purple Open button.",
            multiline = true
        )
        apiKeyField = addInput(root, "Gemini API key", "Paste your Gemini API key", password = true)
        modelField = addInput(root, "Gemini model ID", "gemini-4-hydrogen").apply {
            setText("gemini-4-hydrogen")
        }

        root.addView(Button(this).apply {
            text = "Get a Gemini API key"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/api-keys")))
            }
        }, matchWrap())

        root.addView(TextView(this).apply {
            text = "Widget layout preset"
            textSize = 13f
            setTextColor(Color.rgb(207, 210, 225))
            setPadding(0, dp(13), 0, dp(5))
        })
        sizeSpinner = Spinner(this)
        sizeSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Compact · 2×1", "Square · 2×2", "Wide · 4×2")
        )
        root.addView(sizeSpinner, matchWrap())

        root.addView(Button(this).apply {
            text = "Choose image from phone (optional)"
            setOnClickListener { chooseImage() }
        }, matchWrap())

        imageStatus = TextView(this).apply {
            text = "No local image selected. The webpage's preview image will be used when available."
            textSize = 12f
            setTextColor(Color.rgb(166, 171, 193))
            setPadding(0, dp(4), 0, dp(10))
        }
        root.addView(imageStatus)

        val generateButton = Button(this).apply {
            text = "Generate widget with AI"
            setOnClickListener { generateDesign(this) }
        }
        root.addView(generateButton, matchWrap())

        status = TextView(this).apply {
            text = "Paste a link. Generate a widget with AI, or create a shortcut directly."
            textSize = 13f
            setTextColor(Color.rgb(198, 202, 219))
            setPadding(0, dp(14), 0, dp(12))
        }
        root.addView(status)

        addWidgetButton = Button(this).apply {
            text = "Add Android widget"
            isEnabled = false
            setOnClickListener { pinWidget() }
        }
        root.addView(addWidgetButton, matchWrap())

        shortcutButton = Button(this).apply {
            text = "Create shortcut from link"
            isEnabled = true
            setOnClickListener { pinShortcut() }
        }
        root.addView(shortcutButton, matchWrap())

        root.addView(TextView(this).apply {
            text = "Android launchers decide the actual widget grid size. Presets adjust layout density; resize the widget on your home screen to set its final footprint. The AI creates a safe native design, not executable code."
            textSize = 12f
            setTextColor(Color.rgb(150, 157, 181))
            setPadding(0, dp(18), 0, 0)
        })

        latestDesign = WidgetPreferences.getLatest(this)
        if (latestDesign != null) {
            addWidgetButton.isEnabled = true
            status.text = "Saved widget design ready: ${latestDesign?.title}"
        }
    }

    private fun addInput(
        parent: LinearLayout,
        label: String,
        hint: String,
        multiline: Boolean = false,
        password: Boolean = false
    ): EditText {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(Color.rgb(207, 210, 225))
            setPadding(0, dp(12), 0, dp(5))
        })
        val edit = EditText(this).apply {
            this.hint = hint
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(123, 130, 154))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setBackgroundColor(Color.rgb(37, 43, 62))
            if (multiline) {
                minLines = 3
                maxLines = 5
                gravity = android.view.Gravity.TOP
            } else {
                setSingleLine(true)
            }
            if (password) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
        }
        parent.addView(
            edit,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        return edit
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        topMargin = dp(7)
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
            imageStatus.text = "Local image selected."
            Toast.makeText(this, "Image selected", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generateDesign(button: Button) {
        val url = normalizeUrl(urlField.text.toString().trim())
        val key = apiKeyField.text.toString().trim()
        val model = modelField.text.toString().trim()
        val imageUri = selectedImageUri
        val instruction = promptField.text.toString().trim().ifBlank {
            "Create a clear, attractive link card with a readable title and one action button."
        }
        val size = when (sizeSpinner.selectedItemPosition) {
            1 -> "square"
            2 -> "wide"
            else -> "compact"
        }

        if (!isValidWebUrl(url)) {
            status.text = "Enter a valid HTTP or HTTPS link."
            return
        }
        if (key.isBlank()) {
            status.text = "Paste a Gemini API key first. A key is needed for AI widget generation."
            return
        }

        button.isEnabled = false
        addWidgetButton.isEnabled = false
        status.text = "Reading the page and asking Gemini to design your widget…"

        executor.execute {
            try {
                val metadata = try {
                    LinkReader.read(url)
                } catch (_: Exception) {
                    LinkMetadata(url, URL(url).host.removePrefix("www."), "", "")
                }
                val design = GeminiClient.generate(
                    apiKey = key,
                    model = model,
                    instruction = instruction,
                    metadata = metadata,
                    imageUri = imageUri,
                    sizePreset = size
                )
                WidgetPreferences.saveLatest(this, design)
                runOnUiThread {
                    latestDesign = design
                    status.text = "Design ready: ${design.title}\nYou can now add it as an Android widget."
                    addWidgetButton.isEnabled = true
                    button.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Could not generate the widget: ${error.message ?: "Unknown error"}"
                    button.isEnabled = true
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
        val manager = android.appwidget.AppWidgetManager.getInstance(this)
        if (android.os.Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
            val accepted = manager.requestPinAppWidget(
                ComponentName(this, LinkWidgetProvider::class.java),
                null,
                null
            )
            status.text = if (accepted) {
                "Confirm the widget pin request in your launcher."
            } else {
                "Your launcher does not support direct pinning. Long-press the home screen, open Widgets and choose LinkWidget AI."
            }
        } else {
            status.text = "Long-press the home screen, open Widgets and choose LinkWidget AI."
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
            val info = ShortcutInfo.Builder(this, "link_${url.hashCode()}")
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
            status.text = "Could not create shortcut: ${error.message}"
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
