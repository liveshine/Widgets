package com.liveshine.linkwidget

import android.content.Context
import android.graphics.Color
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class WidgetAction(val label: String, val url: String)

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
    val sizePreset: String,
    val kind: String = "text",
    val eyebrow: String = "",
    val metricValue: String = "",
    val metricLabel: String = "",
    val progressPercent: Int = 0,
    val items: List<String> = emptyList(),
    val actions: List<WidgetAction> = emptyList()
) {
    fun toJson(): String {
        val itemArray = JSONArray()
        items.take(5).forEach { itemArray.put(it.take(70)) }
        val actionArray = JSONArray()
        actions.take(3).forEach {
            actionArray.put(JSONObject().put("label", it.label.take(22)).put("url", it.url))
        }
        return JSONObject()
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
            .put("kind", kind)
            .put("eyebrow", eyebrow)
            .put("metricValue", metricValue)
            .put("metricLabel", metricLabel)
            .put("progressPercent", progressPercent.coerceIn(0, 100))
            .put("items", itemArray)
            .put("actions", actionArray)
            .toString()
    }

    fun background(): Int = parseColor(backgroundColor, Color.rgb(9, 11, 8))
    fun foreground(): Int = parseColor(textColor, Color.WHITE)
    fun accent(): Int = parseColor(accentColor, Color.rgb(216, 245, 0))

    companion object {
        private val allowedKinds = setOf(
            "text", "image", "metric", "progress", "list",
            "actions", "clock", "calendar", "media"
        )

        fun fromJson(raw: String): WidgetDesign? {
            return try {
                val json = JSONObject(raw)
                val url = json.optString("url").trim()
                if (url.isNotBlank() && !isWebUrl(url)) return null

                val parsedItems = ArrayList<String>()
                val array = json.optJSONArray("items") ?: JSONArray()
                for (i in 0 until minOf(array.length(), 5)) {
                    val item = array.optString(i).trim()
                    if (item.isNotBlank()) parsedItems.add(item.take(70))
                }

                val parsedActions = ArrayList<WidgetAction>()
                val actionArray = json.optJSONArray("actions") ?: JSONArray()
                for (i in 0 until minOf(actionArray.length(), 3)) {
                    val action = actionArray.optJSONObject(i) ?: continue
                    val label = action.optString("label").trim().take(22)
                    val destination = action.optString("url").trim()
                    if (label.isNotBlank() && isWebUrl(destination)) {
                        parsedActions.add(WidgetAction(label, destination))
                    }
                }

                val rawKind = json.optString("kind", "text").lowercase()
                WidgetDesign(
                    url = url,
                    title = json.optString("title", "Your widget").ifBlank { "Your widget" }.take(50),
                    subtitle = json.optString("subtitle", "Tap to open").take(100),
                    buttonLabel = json.optString("buttonLabel", "OPEN").ifBlank { "OPEN" }.take(18),
                    imageUri = json.optString("imageUri"),
                    imageUrl = json.optString("imageUrl"),
                    backgroundColor = validColor(json.optString("backgroundColor"), "#090B08"),
                    textColor = validColor(json.optString("textColor"), "#FFFFFF"),
                    accentColor = validColor(json.optString("accentColor"), "#D8F500"),
                    sizePreset = json.optString("sizePreset", "responsive"),
                    kind = if (rawKind in allowedKinds) rawKind else "text",
                    eyebrow = json.optString("eyebrow").take(36),
                    metricValue = json.optString("metricValue").take(18),
                    metricLabel = json.optString("metricLabel").take(50),
                    progressPercent = json.optInt("progressPercent", 0).coerceIn(0, 100),
                    items = parsedItems,
                    actions = parsedActions
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun isWebUrl(value: String): Boolean {
            return try {
                val uri = Uri.parse(value)
                (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
            } catch (_: Exception) {
                false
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

    private const val RECENT = "recent_designs"

    fun saveLatest(context: Context, design: WidgetDesign) {
        val recent = getRecent(context)
            .filterNot { it.url == design.url && it.title.equals(design.title, ignoreCase = true) }
            .toMutableList()
        recent.add(0, design)
        val recentJson = JSONArray().apply {
            recent.take(20).forEach { put(it.toJson()) }
        }
        prefs(context).edit()
            .putString(LATEST, design.toJson())
            .putString(RECENT, recentJson.toString())
            .apply()
    }

    fun getLatest(context: Context): WidgetDesign? =
        prefs(context).getString(LATEST, null)?.let { WidgetDesign.fromJson(it) }

    fun getRecent(context: Context): List<WidgetDesign> {
        val raw = prefs(context).getString(RECENT, null)
            ?: return listOfNotNull(getLatest(context))
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    WidgetDesign.fromJson(array.optString(i))?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            listOfNotNull(getLatest(context))
        }
    }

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
