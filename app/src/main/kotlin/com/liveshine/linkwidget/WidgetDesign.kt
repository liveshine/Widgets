package com.liveshine.linkwidget

import android.content.Context
import android.graphics.Color
import org.json.JSONObject

data class WidgetDesign(
    val url: String,
    val title: String,
    val subtitle: String,
    val buttonLabel: String,
    val imageUri: String,
    val imageUrl: String,
    val backgroundColor: String,
    val textColor: String,
    val accentColor: String,
    val sizePreset: String
) {
    fun toJson(): String = JSONObject()
        .put("url", url)
        .put("title", title)
        .put("subtitle", subtitle)
        .put("buttonLabel", buttonLabel)
        .put("imageUri", imageUri)
        .put("imageUrl", imageUrl)
        .put("backgroundColor", backgroundColor)
        .put("textColor", textColor)
        .put("accentColor", accentColor)
        .put("sizePreset", sizePreset)
        .toString()

    fun background(): Int = parseColor(backgroundColor, Color.rgb(36, 35, 56))
    fun foreground(): Int = parseColor(textColor, Color.WHITE)
    fun accent(): Int = parseColor(accentColor, Color.rgb(157, 139, 255))

    companion object {
        fun fromJson(raw: String): WidgetDesign? {
            return try {
                val json = JSONObject(raw)
                val url = json.optString("url").trim()
                if (url.isBlank()) null else WidgetDesign(
                    url = url,
                    title = json.optString("title", "Your link").ifBlank { "Your link" },
                    subtitle = json.optString("subtitle", "Tap to open"),
                    buttonLabel = json.optString("buttonLabel", "OPEN").ifBlank { "OPEN" }.take(18),
                    imageUri = json.optString("imageUri"),
                    imageUrl = json.optString("imageUrl"),
                    backgroundColor = validColor(json.optString("backgroundColor"), "#242338"),
                    textColor = validColor(json.optString("textColor"), "#FFFFFF"),
                    accentColor = validColor(json.optString("accentColor"), "#9D8BFF"),
                    sizePreset = json.optString("sizePreset", "compact")
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun validColor(value: String, fallback: String): String {
            return try {
                Color.parseColor(value)
                value
            } catch (_: Exception) {
                fallback
            }
        }

        private fun parseColor(value: String, fallback: Int): Int {
            return try {
                Color.parseColor(value)
            } catch (_: Exception) {
                fallback
            }
        }
    }
}

object WidgetPreferences {
    private const val PREFS = "link_widget_designs"
    private const val LATEST = "latest_design"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun saveLatest(context: Context, design: WidgetDesign) {
        prefs(context).edit().putString(LATEST, design.toJson()).apply()
    }

    fun getLatest(context: Context): WidgetDesign? =
        prefs(context).getString(LATEST, null)?.let { WidgetDesign.fromJson(it) }

    fun saveForWidget(context: Context, widgetId: Int, design: WidgetDesign) {
        prefs(context).edit().putString("widget_$widgetId", design.toJson()).apply()
    }

    fun getForWidget(context: Context, widgetId: Int): WidgetDesign? {
        val stored = prefs(context).getString("widget_$widgetId", null)
        val raw = stored ?: prefs(context).getString(LATEST, null)
        return raw?.let { WidgetDesign.fromJson(it) }
    }

    fun removeWidgets(context: Context, widgetIds: IntArray) {
        val editor = prefs(context).edit()
        widgetIds.forEach { editor.remove("widget_$it") }
        editor.apply()
    }
}
