package com.ytclean.pro.adblock

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

data class DislikeInfo(
    val dislikes: Long,
    val likes: Long,
    val rating: Double
)

/**
 * Return YouTube Dislike API client with lightweight LRU caching.
 */
object RydClient {

    private val cache = Collections.synchronizedMap(
        object : LinkedHashMap<String, DislikeInfo>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DislikeInfo>?): Boolean {
                return size > 100
            }
        }
    )

    fun parseDislikeJson(body: String): DislikeInfo? {
        if (body.isBlank()) return null
        return try {
            val obj = JSONObject(body)
            DislikeInfo(
                dislikes = obj.optLong("dislikes", 0L),
                likes = obj.optLong("likes", 0L),
                rating = obj.optDouble("rating", 0.0)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun fetch(videoId: String): DislikeInfo? {
        if (videoId.length < 6) return null
        cache[videoId]?.let { return it }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://returnyoutubedislikeapi.com/votes?videoId=$videoId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "YTCleanPro-Android/1.0.0")
            }
            if (conn.responseCode == 200) {
                val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val info = parseDislikeJson(body)
                if (info != null) cache[videoId] = info
                info
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun formatCompact(count: Long): String {
        return when {
            count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }
}
