package com.liveshine.linkwidget

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiClient {
    fun generate(
        apiKey: String,
        model: String,
        instruction: String,
        metadata: LinkMetadata,
        imageUri: String,
        sizePreset: String
    ): WidgetDesign {
        val prompt = """
You design Android home-screen link-card widgets. Return ONLY one valid JSON object.
Do not return markdown, code fences, explanations, HTML, JavaScript, or executable code.
The Android app renders your design using a fixed native layout, so choose concise text and colors only.

Source URL: ${metadata.url}
Page title: ${metadata.title}
Page description: ${metadata.description}
Page preview image URL: ${metadata.imageUrl}
User's local image selected: ${if (imageUri.isBlank()) "no" else "yes"}
Requested size preset: $sizePreset
User's design request: $instruction

Return exactly these JSON fields:
{
  "title": "short widget title, at most 50 characters",
  "subtitle": "short supporting line, at most 90 characters",
  "buttonLabel": "short action label, at most 18 characters",
  "backgroundColor": "#RRGGBB",
  "textColor": "#RRGGBB",
  "accentColor": "#RRGGBB",
  "imageUrl": "use the supplied page preview image URL or an empty string"
}

Keep the source URL unchanged; it is the tap destination. Do not invent or rewrite URLs.
The design must remain readable at the requested size. Use strong contrast.
""".trimIndent()

        val request = JSONObject()
            .put("model", model.ifBlank { "gemini-4-hydrogen" })
            .put("input", prompt)
            .put("store", false)

        val connection = URL("https://generativelanguage.googleapis.com/v1beta/interactions")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            val responseText = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val message = try {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                } catch (_: Exception) {
                    null
                }
                throw IllegalStateException(
                    message?.takeIf { it.isNotBlank() } ?: "Gemini API returned HTTP $code"
                )
            }

            val outputText = extractText(JSONObject(responseText))
            val jsonStart = outputText.indexOf('{')
            val jsonEnd = outputText.lastIndexOf('}')
            if (jsonStart < 0 || jsonEnd <= jsonStart) {
                throw IllegalStateException("Gemini returned text instead of a widget design. Try again.")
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
                backgroundColor = safeColor(designJson.optString("backgroundColor"), "#242338"),
                textColor = safeColor(designJson.optString("textColor"), "#FFFFFF"),
                accentColor = safeColor(designJson.optString("accentColor"), "#9D8BFF"),
                sizePreset = sizePreset
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun extractText(body: JSONObject): String {
        body.optString("output_text").takeIf { it.isNotBlank() }?.let { return it }
        val steps = body.optJSONArray("steps") ?: JSONArray()
        val parts = ArrayList<String>()
        for (i in 0 until steps.length()) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") continue
            val content = step.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val block = content.optJSONObject(j) ?: continue
                if (block.optString("type") == "text") {
                    block.optString("text").takeIf { it.isNotBlank() }?.let(parts::add)
                }
            }
        }
        return parts.joinToString("\n")
    }

    private fun safeColor(value: String, fallback: String): String {
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(value)) value else fallback
    }
}
