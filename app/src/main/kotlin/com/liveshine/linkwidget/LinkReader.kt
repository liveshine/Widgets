package com.liveshine.linkwidget

import java.net.HttpURLConnection
import java.net.URL

data class LinkMetadata(
    val url: String,
    val title: String,
    val description: String,
    val imageUrl: String
)

object LinkReader {
    fun read(url: String): LinkMetadata {
        val fallbackTitle = try {
            URL(url).host.removePrefix("www.")
        } catch (_: Exception) {
            url
        }

        var title = fallbackTitle
        var description = ""
        var imageUrl = ""
        val connection = URL(url).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 9000
            connection.readTimeout = 9000
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
            )
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")

            if (connection.responseCode in 200..299) {
                val html = connection.inputStream.bufferedReader().use { reader ->
                    val out = StringBuilder()
                    val buffer = CharArray(8192)
                    var total = 0
                    while (total < 500_000) {
                        val count = reader.read(buffer, 0, minOf(buffer.size, 500_000 - total))
                        if (count <= 0) break
                        out.append(buffer, 0, count)
                        total += count
                    }
                    out.toString()
                }

                title = decode(findTitle(html)).ifBlank { title }
                description = decode(findMeta(html, "og:description"))
                    .ifBlank { decode(findMeta(html, "description")) }
                val image = findMeta(html, "og:image")
                    .ifBlank { findMeta(html, "twitter:image") }
                imageUrl = try {
                    if (image.isBlank()) "" else URL(URL(url), image).toString()
                } catch (_: Exception) {
                    ""
                }
            }
        } finally {
            connection.disconnect()
        }

        return LinkMetadata(url, title.take(100), description.take(220), imageUrl)
    }

    private fun findTitle(html: String): String {
        val match = Regex(
            "<title[^>]*>(.*?)</title>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)
        return match?.groupValues?.getOrNull(1)
            ?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
    }

    private fun findMeta(html: String, key: String): String {
        val tags = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html)
        for (tag in tags) {
            val raw = tag.value
            val name = Regex(
                """(?:name|property)\s*=\s*["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.groupValues?.getOrNull(1)
            if (!name.equals(key, ignoreCase = true)) continue
            return Regex(
                """content\s*=\s*["']([^"']*)["']""",
                RegexOption.IGNORE_CASE
            ).find(raw)?.groupValues?.getOrNull(1).orEmpty()
        }
        return ""
    }

    private fun decode(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#x27;", "'")
        .trim()
}
