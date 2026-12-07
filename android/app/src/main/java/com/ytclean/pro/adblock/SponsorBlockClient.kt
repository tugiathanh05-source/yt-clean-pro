package com.ytclean.pro.adblock

import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Collections

data class SponsorSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)

/**
 * Privacy-preserving SponsorBlock API client using 4-char SHA-256 videoId hash prefix.
 */
object SponsorBlockClient {

    private val cache = Collections.synchronizedMap(
        object : LinkedHashMap<String, List<SponsorSegment>>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SponsorSegment>>?): Boolean {
                return size > 100
            }
        }
    )

    fun sha256Prefix(videoId: String, prefixLen: Int = 4): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.substring(0, prefixLen.coerceAtMost(sb.length))
    }

    fun parseSegmentsForVideo(jsonBody: String, videoId: String): List<SponsorSegment> {
        if (jsonBody.isBlank()) return emptyList()
        val result = mutableListOf<SponsorSegment>()
        try {
            val arr = JSONArray(jsonBody)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("videoID") != videoId) continue
                val segs = item.optJSONArray("segments") ?: continue
                for (j in 0 until segs.length()) {
                    val segObj = segs.optJSONObject(j) ?: continue
                    val cat = segObj.optString("category", "sponsor")
                    val pair = segObj.optJSONArray("segment") ?: continue
                    if (pair.length() >= 2) {
                        val start = pair.optDouble(0, -1.0)
                        val end = pair.optDouble(1, -1.0)
                        if (start >= 0.0 && end > start + 0.5) {
                            result.add(SponsorSegment(start, end, cat))
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        return result.sortedBy { it.startSec }
    }

    fun fetchSegments(videoId: String): List<SponsorSegment> {
        if (videoId.length < 6) return emptyList()
        cache[videoId]?.let { return it }

        val prefix = sha256Prefix(videoId, 4)
        val endpoint = "https://sponsor.ajay.app/api/skipSegments/$prefix" +
            "?categories=%5B%22sponsor%22%2C%22selfpromo%22%2C%22interaction%22%2C%22intro%22%2C%22outro%22%2C%22music_offtopic%22%5D"
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "YTCleanPro-Android/1.0.0")
            }
            if (conn.responseCode == 200) {
                val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val parsed = parseSegmentsForVideo(body, videoId)
                cache[videoId] = parsed
                parsed
            } else {
                cache[videoId] = emptyList()
                emptyList()
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    fun toJsonArrayString(segments: List<SponsorSegment>): String {
        val arr = JSONArray()
        for (s in segments) {
            val obj = org.json.JSONObject()
            obj.put("start", s.startSec)
            obj.put("end", s.endSec)
            obj.put("category", s.category)
            arr.put(obj)
        }
        return arr.toString()
    }
}
