package com.liveshine.linkwidget

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

object GeminiClient {
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    private const val MAX_SERVER_ATTEMPTS = 4
    private val RETRYABLE_CODES = setOf(429, 500, 502, 503, 504)
    private val supportedKinds = setOf("text", "image", "metric", "progress", "list", "actions", "clock", "calendar", "media")

    fun generate(
        apiKey: String,
        model: String,
        instruction: String,
        metadata: LinkMetadata,
        imageUri: String,
        sizePreset: String,
        templateHint: String = "auto",
        onRetry: (String) -> Unit = {}
    ): WidgetDesign {
        val modelId = model.trim().ifBlank { DEFAULT_MODEL }
        require(Regex("^[A-Za-z0-9._-]{1,100}$").matches(modelId)) {
            "The model ID contains unsupported characters."
        }
        val requestedKind = templateHint.lowercase().takeIf {
            it == "auto" || it in supportedKinds
        } ?: "auto"

        val prompt = """
You are an expert Android home-screen widget designer. Return one valid JSON object only.
No markdown, code fences, HTML, JavaScript, executable code, comments, or explanations.
The app uses a responsive native widget renderer. Design a complete, glanceable widget.

Available templates:
- text: elegant text and one primary link action
- image: dominant image with short title and caption
- metric: one large number/value with a label and supporting detail
- progress: percentage/progress indicator with a clear label
- list: compact scannable list of up to 5 items
- actions: up to 3 quick links; each action URL must be copied exactly from the allowed URLs
- clock: large current local time and date; the app will render the device time
- calendar: current date and up to 5 user-supplied agenda items
- media: artwork-led music/podcast card that opens its source; do not claim to control playback

Requested template: $requestedKind (use the most suitable if auto)
Source URL (main widget destination): ${metadata.url}
Page title: ${metadata.title}
Page description: ${metadata.description}
Page preview image: ${metadata.imageUrl}
User-selected local image: ${if (imageUri.isBlank()) "no" else "yes"}
Widget size preference: $sizePreset
User's instructions: ${instruction.take(700)}

Visual quality:
- Readable at compact phone-widget sizes. Keep text concise.
- Strong hierarchy, restrained spacing, accessible contrast.
- Prefer colors that complement the user's request, not a forced palette.
- Return #RRGGBB colors only.
- Use the image URL supplied above or empty string. Never make up image URLs.
- The widget tap destination stays the source URL. If the source URL is blank, design a standalone widget with no external link or actions; tapping its card returns to the app.
- Do not invent live data, dates, events, weather, battery status or statistics.
- Clock widgets must not contain fake time; the app renders current device time.
- For calendar/list items, only use facts the user supplied; otherwise return an empty items array.
- Metrics and progress values may only contain values described in the user's instructions.
- Action URLs must be exact URLs in the user's instructions or the source URL.

Return exactly this JSON structure:
{
  "kind": "one supported template name",
  "eyebrow": "tiny optional category label",
  "title": "at most 50 characters",
  "subtitle": "at most 100 characters",
  "metricValue": "short numeric/value text or empty",
  "metricLabel": "short label or empty",
  "progressPercent": 0,
  "items": ["up to 5 concise items"],
  "actions": [{"label": "short action", "url": "exact allowed URL"}],
  "buttonLabel": "at most 18 characters",
  "backgroundColor": "#RRGGBB",
  "textColor": "#RRGGBB",
  "accentColor": "#RRGGBB",
  "imageUrl": "provided page preview URL or empty string"
}
""".trimIndent()

        val request = JSONObject()
            .put("contents", JSONArray().put(
                JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            ))
            .put("generationConfig", JSONObject()
                .put("responseMimeType", "application/json")
                .put("temperature", 0.2)
                .put("maxOutputTokens", 1200))

        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent")
        var lastFailure: Exception? = null
        var serverAttempts = 0
        var timeoutAttempts = 0

        while (serverAttempts < MAX_SERVER_ATTEMPTS) {
            val connection = endpoint.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 30_000
                connection.readTimeout = 120_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("x-goog-api-key", apiKey)
                connection.outputStream.use {
                    it.write(request.toString().toByteArray(Charsets.UTF_8))
                }

                val code = connection.responseCode
                val responseText = (
                    if (code in 200..299) connection.inputStream else connection.errorStream
                )?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    val message = try {
                        JSONObject(responseText).optJSONObject("error")?.optString("message")
                    } catch (_: Exception) { null }
                    val detail = message?.takeIf { it.isNotBlank() }
                        ?: "The provider did not return an error description."

                    if (code in RETRYABLE_CODES && serverAttempts < MAX_SERVER_ATTEMPTS - 1) {
                        val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L)
                        val delayMs = retryAfter?.times(1000L) ?: (2_000L shl serverAttempts)
                        serverAttempts++
                        onRetry("Gemini is temporarily busy (HTTP $code). Retrying $serverAttempts/3…")
                        Thread.sleep(delayMs)
                        continue
                    }

                    val help = when (code) {
                        400 -> "Check the model ID and request settings."
                        401, 403 -> "Check that this API key is valid and allowed to use the Gemini API."
                        404 -> "This model is not available for this API key. Try $DEFAULT_MODEL."
                        429 -> "The API quota or rate limit was reached. Check your AI Studio usage limits."
                        503 -> "Google's Gemini service is overloaded. Try again later or switch models."
                        else -> "Check your internet connection and Gemini API status."
                    }
                    throw IllegalStateException("Gemini API HTTP $code: $detail $help")
                }

                return parseDesign(responseText, metadata, imageUri, sizePreset, requestedKind, instruction)
            } catch (error: SocketTimeoutException) {
                lastFailure = error
                timeoutAttempts++
                if (timeoutAttempts >= 3) {
                    throw IllegalStateException(
                        "Gemini did not finish within 120 seconds after 2 retries. Try Gemini 3.5 Flash-Lite or check your connection/API quota.",
                        error
                    )
                }
                onRetry("Gemini is taking longer than usual. Retrying ${timeoutAttempts}/2…")
                Thread.sleep(1_000L)
            } catch (error: IOException) {
                lastFailure = error
                if (serverAttempts >= MAX_SERVER_ATTEMPTS - 1) {
                    throw IllegalStateException("Could not connect to Gemini. Check your internet connection and try again.", error)
                }
                serverAttempts++
                onRetry("Network connection interrupted. Retrying $serverAttempts/2…")
                Thread.sleep(1_200L shl (serverAttempts - 1))
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("Gemini could not complete the request. Please try again.", lastFailure)
    }

    private fun parseDesign(
        responseText: String,
        metadata: LinkMetadata,
        imageUri: String,
        sizePreset: String,
        requestedKind: String,
        instruction: String
    ): WidgetDesign {
        val body = JSONObject(responseText)
        val candidates = body.optJSONArray("candidates") ?: JSONArray()
        val candidate = candidates.optJSONObject(0)
        val parts = candidate?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val outputText = buildString {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                part.optString("text").takeIf { it.isNotBlank() }?.let { append(it) }
            }
        }

        if (outputText.isBlank()) {
            val reason = candidate?.optString("finishReason").orEmpty()
            val blockReason = body.optJSONObject("promptFeedback")?.optString("blockReason")
            throw IllegalStateException(
                "Gemini returned no widget design. Finish reason: " +
                    (reason.ifBlank { blockReason ?: "not provided" }) + "."
            )
        }

        val start = outputText.indexOf('{')
        val end = outputText.lastIndexOf('}')
        if (start < 0 || end <= start) {
            throw IllegalStateException("Gemini returned an invalid widget design. Please try again.")
        }
        val json = JSONObject(outputText.substring(start, end + 1))
        val rawKind = json.optString("kind", "text").lowercase()
        val kind = if (requestedKind == "auto") rawKind.takeIf { it in supportedKinds } ?: "text" else requestedKind

        val allowedUrls = LinkedHashSet<String>()
        if (metadata.url.isNotBlank()) allowedUrls.add(metadata.url)
        Regex("""https?://[^\s<>"']+""").findAll(instruction).forEach {
            allowedUrls.add(it.value.trimEnd('.', ',', ';', ')', ']'))
        }
        val actions = ArrayList<WidgetAction>()
        val actionArray = json.optJSONArray("actions") ?: JSONArray()
        for (i in 0 until minOf(actionArray.length(), 3)) {
            val action = actionArray.optJSONObject(i) ?: continue
            val label = action.optString("label").trim().take(22)
            val destination = action.optString("url").trim()
            if (label.isNotBlank() && destination in allowedUrls) actions.add(WidgetAction(label, destination))
        }
        val items = ArrayList<String>()
        val itemArray = json.optJSONArray("items") ?: JSONArray()
        for (i in 0 until minOf(itemArray.length(), 5)) {
            val item = itemArray.optString(i).trim()
            if (item.isNotBlank()) items.add(item.take(70))
        }

        return WidgetDesign(
            url = metadata.url,
            title = json.optString("title", metadata.title).ifBlank { metadata.title }.take(50),
            subtitle = json.optString("subtitle", metadata.description).take(100),
            buttonLabel = json.optString("buttonLabel", "OPEN").ifBlank { "OPEN" }.take(18),
            imageUri = imageUri,
            imageUrl = if (imageUri.isNotBlank()) "" else json.optString("imageUrl", metadata.imageUrl).ifBlank { metadata.imageUrl },
            backgroundColor = safeColor(json.optString("backgroundColor"), "#101218"),
            textColor = safeColor(json.optString("textColor"), "#FFFFFF"),
            accentColor = safeColor(json.optString("accentColor"), "#C9F227"),
            sizePreset = sizePreset,
            kind = kind,
            eyebrow = json.optString("eyebrow").take(36),
            metricValue = json.optString("metricValue").take(18),
            metricLabel = json.optString("metricLabel").take(50),
            progressPercent = json.optInt("progressPercent", 0).coerceIn(0, 100),
            items = items,
            actions = actions
        )
    }

    private fun safeColor(value: String, fallback: String): String =
        if (Regex("^#[0-9A-Fa-f]{6}$").matches(value)) value else fallback
}
