package com.ytclean.pro.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?
)

object GitHubUpdater {
    private const val API_URL = "https://api.github.com/repos/tugiathanh05-source/yt-clean-pro/releases/latest"

    fun checkLatestRelease(): ReleaseInfo? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "YTCleanPro-Android/1.0.0")
            }
            if (conn.responseCode != 200) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            val obj = JSONObject(body)
            val tag = obj.optString("tag_name", "")
            val html = obj.optString("html_url", "https://github.com/tugiathanh05-source/yt-clean-pro/releases")
            var apkUrl: String? = null
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url", "").ifBlank { null }
                        break
                    }
                }
            }
            ReleaseInfo(tag, html, apkUrl)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
