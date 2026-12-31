package com.liveshine.linkwidget

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

object GeminiClient {
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    private const val MAX_SERVER_ATTEMPTS = 3
    private val RETRYABLE_CODES = setOf(429, 500, 502, 503, 504)

    fun generate(
        apiKey: String,
        model: String,
        instruction: String,
        metadata: LinkMetadata,
        imageUri: String,
        sizePreset: String,
        onRetry: (String) -> Unit = {}
    ): WidgetDesign {
        val modelId = model.trim().ifBlank { DEFAULT_MODEL }
        require(Regex("^[A-Za-z0-9._-]{1,100}$").matches(modelId)) {
            "The model ID contains unsupported characters."
        }

        val prompt = """
You design attractive Android home-screen link-card widgets. Return one JSON object only.
Do not return markdown, code fences, HTML, JavaScript, executable code, or explanations.
The app uses a fixed native Android layout. You may only choose short text and colors.

Visual direction: premium toy-studio interface, near-black surfaces, bright lime accents,
high contrast, friendly modern typography, clean and readable on small widgets.

Source URL: ${metadata.url}
Page title: ${metadata.title}
Page description: ${metadata.description}
Page preview image URL: ${metadata.imageUrl}
User selected local image: ${if (imageUri.isBlank()) "no" else "yes"}
Requested size: $sizePreset
User design request: ${instruction.take(500)}

Return exactly these JSON fields:
{
  "title": "short title, at most 50 characters",
  "subtitle": "supporting line, at most 90 characters",
  "buttonLabel": "action label, at most 18 characters",
  "backgroundColor": "#RRGGBB",
  "textColor": "#RRGGBB",
  "accentColor": "#RRGGBB",
  "imageUrl": "the supplied page preview image URL, or an empty string"
}

Never invent or rewrite the source URL. Use the provided preview image URL only.
Keep text concise. Use readable contrast and a near-black background with a lime accent.
""".trimIndent()

        val request = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.2)
                    .put("maxOutputTokens", 768)
            )

        val endpoint = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
        )

        var lastFailure: Exception? = null
        var serverAttempts = 0
        var timeoutAttempts = 0

        while (serverAttempts < MAX_SERVER_ATTEMPTS) {
            val connection = endpoint.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 45_000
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
                    } catch (_: Exception) {
                        null
                    }
                    val detail = message?.takeIf { it.isNotBlank() }
                        ?: "The provider did not return an error description."

                    if (code in RETRYABLE_CODES && serverAttempts < MAX_SERVER_ATTEMPTS - 1) {
                        val retryAfter = connection.getHeaderField("Retry-After")
                            ?.toLongOrNull()?.coerceIn(1L, 5L)
                        val delayMs = retryAfter?.times(1000L)
                            ?: (1_200L shl serverAttempts)
                        serverAttempts++
                        onRetry("Gemini is temporarily busy (HTTP $code). Retrying $serverAttempts/2…")
                        Thread.sleep(delayMs)
                        continue
                    }

                    val help = when (code) {
                        400 -> "Check the model ID and request settings."
                        401, 403 -> "Check that this API key is valid and allowed to use the Gemini API."
                        404 -> "This model is not available for this API key. Try $DEFAULT_MODEL or gemini-3.8-flash."
                        429 -> "The API quota or rate limit was reached. Check your AI Studio usage limits."
                        503 -> "Google's Gemini service is overloaded. Try again later or switch models."
                        else -> "Check your internet connection and Gemini API status."
                    }
                    throw IllegalStateException("Gemini API HTTP $code: $detail $help")
                }

                return parseDesign(responseText, metadata, imageUri, sizePreset)
            } catch (error: SocketTimeoutException) {
                lastFailure = error
                timeoutAttempts++
                if (timeoutAttempts >= 2) {
                    throw IllegalStateException(
                        "Gemini did not respond before the 45-second limit, even after one retry. " +
                            "This can be caused by temporary provider load or a slow connection. " +
                            "Try again, or select $DEFAULT_MODEL.",
                        error
                    )
                }
                onRetry("Gemini took too long to respond. Retrying once…")
                Thread.sleep(1_000L)
            } catch (error: IOException) {
                lastFailure = error
                if (serverAttempts >= MAX_SERVER_ATTEMPTS - 1) {
                    throw IllegalStateException(
                        "Could not connect to Gemini. Check your internet connection and try again.",
                        error
                    )
                }
                serverAttempts++
                onRetry("Network connection interrupted. Retrying $serverAttempts/2…")
                Thread.sleep(1_200L shl (serverAttempts - 1))
            } finally {
                connection.disconnect()
            }
        }

        throw IllegalStateException(
            "Gemini could not complete the request. Please try again.",
            lastFailure
        )
    }

    private fun parseDesign(
        responseText: String,
        metadata: LinkMetadata,
        imageUri: String,
        sizePreset: String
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
                "Gemini returned no widget design${blockReason?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}. " +
                    "Finish reason: ${reason.ifBlank { "not provided" }}."
            )
        }

        val jsonStart = outputText.indexOf('{')
        val jsonEnd = outputText.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) {
            throw IllegalStateException("Gemini returned an invalid widget design. Please try again.")
        }

        val designJson = JSONObject(outputText.substring(jsonStart, jsonEnd + 1))
        return WidgetDesign(
            url = metadata.url,
            title = designJson.optString("title", metadata.title)
                .ifBlank { metadata.title }.take(50),
            subtitle = designJson.optString("subtitle", metadata.description).take(90),
            buttonLabel = designJson.optString("buttonLabel", "OPEN")
                .ifBlank { "OPEN" }.take(18),
            imageUri = imageUri,
            imageUrl = if (imageUri.isNotBlank()) "" else
                designJson.optString("imageUrl", metadata.imageUrl).ifBlank { metadata.imageUrl },
            backgroundColor = safeColor(designJson.optString("backgroundColor"), "#090B08"),
            textColor = safeColor(designJson.optString("textColor"), "#FFFFFF"),
            accentColor = safeColor(designJson.optString("accentColor"), "#D8F500"),
            sizePreset = sizePreset
        )
    }

    private fun safeColor(value: String, fallback: String): String =
        if (Regex("^#[0-9A-Fa-f]{6}$").matches(value)) value else fallback
}
