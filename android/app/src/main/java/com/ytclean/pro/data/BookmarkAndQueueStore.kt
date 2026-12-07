package com.ytclean.pro.data

import org.json.JSONArray
import org.json.JSONObject

data class VideoBookmark(
    val title: String,
    val url: String,
    val timestampSec: Int,
    val savedAtMs: Long = System.currentTimeMillis()
)

data class QueueItem(
    val title: String,
    val url: String
)

data class RidePlaylist(
    val name: String,
    val url: String
)

object BookmarkAndQueueStore {

    fun parseBookmarks(jsonStr: String): MutableList<VideoBookmark> {
        val list = mutableListOf<VideoBookmark>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    VideoBookmark(
                        title = o.optString("title", "Video"),
                        url = o.optString("url", ""),
                        timestampSec = o.optInt("timestampSec", 0),
                        savedAtMs = o.optLong("savedAtMs", 0L)
                    )
                )
            }
        } catch (_: Throwable) {}
        return list
    }

    fun serializeBookmarks(items: List<VideoBookmark>): String {
        val arr = JSONArray()
        for (b in items) {
            arr.put(JSONObject().apply {
                put("title", b.title)
                put("url", b.url)
                put("timestampSec", b.timestampSec)
                put("savedAtMs", b.savedAtMs)
            })
        }
        return arr.toString()
    }

    fun parseQueue(jsonStr: String): MutableList<QueueItem> {
        val list = mutableListOf<QueueItem>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "")
                if (url.isNotBlank()) {
                    list.add(QueueItem(o.optString("title", "Video"), url))
                }
            }
        } catch (_: Throwable) {}
        return list
    }

    fun serializeQueue(items: List<QueueItem>): String {
        val arr = JSONArray()
        for (q in items) {
            arr.put(JSONObject().apply {
                put("title", q.title)
                put("url", q.url)
            })
        }
        return arr.toString()
    }

    fun parseRidePlaylists(jsonStr: String): MutableList<RidePlaylist> {
        val list = mutableListOf<RidePlaylist>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "")
                val url = o.optString("url", "")
                if (name.isNotBlank() && url.isNotBlank()) {
                    list.add(RidePlaylist(name, url))
                }
            }
        } catch (_: Throwable) {}
        return list
    }

    fun serializeRidePlaylists(items: List<RidePlaylist>): String {
        val arr = JSONArray()
        for (p in items) {
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("url", p.url)
            })
        }
        return arr.toString()
    }
}
