package com.liveshine.linkwidget

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val downloadUrl: String,
    val releaseUrl: String
)

object AppUpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/liveshine/Widgets/releases/latest"

    fun findUpdate(context: Context): AppUpdate? {
        val installedVersion = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        } catch (_: Exception) {
            return null
        }

        val connection = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 12_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "WidgetStudio-Android-Updater")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null

            val releaseBody = release.optString("body")
            val versionCode = Regex("(?m)^VERSION_CODE=(\\d+)\\s*$")
                .find(releaseBody)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
            if (versionCode <= installedVersion) return null

            val versionName = Regex("(?m)^VERSION_NAME=([^\\r\\n]+)")
                .find(releaseBody)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() } ?: release.optString("name", "New version")

            val assets = release.optJSONArray("assets") ?: return null
            var downloadUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (asset.optString("name") == "widget-studio.apk") {
                    downloadUrl = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                    break
                }
            }

            val apkUrl = downloadUrl ?: return null
            return AppUpdate(
                versionCode = versionCode,
                versionName = versionName,
                downloadUrl = apkUrl,
                releaseUrl = release.optString("html_url")
            )
        } finally {
            connection.disconnect()
        }
    }
}
