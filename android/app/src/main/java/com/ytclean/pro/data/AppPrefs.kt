package com.ytclean.pro.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class AppPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("yt_clean_pro_prefs", Context.MODE_PRIVATE)

    var adBlockEnabled: Boolean
        get() = prefs.getBoolean("ad_block", true)
        set(v) = prefs.edit().putBoolean("ad_block", v).apply()

    var sponsorBlockEnabled: Boolean
        get() = prefs.getBoolean("sponsor_block", true)
        set(v) = prefs.edit().putBoolean("sponsor_block", v).apply()

    var rydEnabled: Boolean
        get() = prefs.getBoolean("ryd_enabled", true)
        set(v) = prefs.edit().putBoolean("ryd_enabled", v).apply()

    var backgroundPlayEnabled: Boolean
        get() = prefs.getBoolean("background_play", true)
        set(v) = prefs.edit().putBoolean("background_play", v).apply()

    var autoNextEnabled: Boolean
        get() = prefs.getBoolean("auto_next", true)
        set(v) = prefs.edit().putBoolean("auto_next", v).apply()

    var amoledBlackEnabled: Boolean
        get() = prefs.getBoolean("amoled_black", true)
        set(v) = prefs.edit().putBoolean("amoled_black", v).apply()

    var hideShorts: Boolean
        get() = prefs.getBoolean("hide_shorts", false)
        set(v) = prefs.edit().putBoolean("hide_shorts", v).apply()

    var hideComments: Boolean
        get() = prefs.getBoolean("hide_comments", false)
        set(v) = prefs.edit().putBoolean("hide_comments", v).apply()

    var hideEndCards: Boolean
        get() = prefs.getBoolean("hide_end_cards", false)
        set(v) = prefs.edit().putBoolean("hide_end_cards", v).apply()

    var audioOnlyMode: Boolean
        get() = prefs.getBoolean("audio_only", false)
        set(v) = prefs.edit().putBoolean("audio_only", v).apply()

    var monoMixEnabled: Boolean
        get() = prefs.getBoolean("mono_mix", false)
        set(v) = prefs.edit().putBoolean("mono_mix", v).apply()

    var incognitoMode: Boolean
        get() = prefs.getBoolean("incognito", false)
        set(v) = prefs.edit().putBoolean("incognito", v).apply()

    var playbackRate: Float
        get() = prefs.getFloat("playback_rate", 1.0f)
        set(v) = prefs.edit().putFloat("playback_rate", v).apply()

    var preferredQuality: String
        get() = prefs.getString("preferred_quality", "hd720") ?: "hd720"
        set(v) = prefs.edit().putString("preferred_quality", v).apply()

    var eqPreset: Int
        get() = prefs.getInt("eq_preset", 0) // 0=Off, 1=Bass, 2=WindRider, 3=VocalPodcast, 4=Balanced
        set(v) = prefs.edit().putInt("eq_preset", v).apply()

    var loudnessGainMb: Int
        get() = prefs.getInt("loudness_mb", 0)
        set(v) = prefs.edit().putInt("loudness_mb", v).apply()

    var blockedKeywords: String
        get() = prefs.getString("blocked_keywords", "") ?: ""
        set(v) = prefs.edit().putString("blocked_keywords", v).apply()

    var blockedCount: Long
        get() = prefs.getLong("blocked_count", 0L)
        set(v) = prefs.edit().putLong("blocked_count", v).apply()

    var autoPipEnabled: Boolean
        get() = prefs.getBoolean("auto_pip", true)
        set(v) = prefs.edit().putBoolean("auto_pip", v).apply()

    var shakeToSkipEnabled: Boolean
        get() = prefs.getBoolean("shake_skip", false)
        set(v) = prefs.edit().putBoolean("shake_skip", v).apply()

    var breakReminderMinutes: Int
        get() = prefs.getInt("break_reminder_min", 0)
        set(v) = prefs.edit().putInt("break_reminder_min", v).apply()

    // Motorbike Rider Pro Pack settings
    var helmetBluetoothName: String
        get() = prefs.getString("helmet_bt_name", "") ?: ""
        set(v) = prefs.edit().putString("helmet_bt_name", v).apply()

    var autoResumeOnHelmetBt: Boolean
        get() = prefs.getBoolean("auto_resume_bt", true)
        set(v) = prefs.edit().putBoolean("auto_resume_bt", v).apply()

    var volumeLongPressTrackControl: Boolean
        get() = prefs.getBoolean("vol_long_press", true)
        set(v) = prefs.edit().putBoolean("vol_long_press", v).apply()

    var speedAdaptiveVolume: Boolean
        get() = prefs.getBoolean("speed_adaptive_vol", false)
        set(v) = prefs.edit().putBoolean("speed_adaptive_vol", v).apply()

    var voiceTimeIntervalMin: Int
        get() = prefs.getInt("voice_time_min", 0) // 0=off, 30, 60
        set(v) = prefs.edit().putInt("voice_time_min", v).apply()

    var lowBatteryVoiceAlert: Boolean
        get() = prefs.getBoolean("low_battery_voice", true)
        set(v) = prefs.edit().putBoolean("low_battery_voice", v).apply()

    var nightDimmerLevel: Float
        get() = prefs.getFloat("night_dimmer", 0.0f) // 0.0..0.75
        set(v) = prefs.edit().putFloat("night_dimmer", v.coerceIn(0f, 0.75f)).apply()

    var lastUrl: String
        get() = prefs.getString("last_url", "https://m.youtube.com/") ?: "https://m.youtube.com/"
        set(v) = prefs.edit().putString("last_url", v).apply()

    var bookmarksJson: String
        get() = prefs.getString("bookmarks_json", "[]") ?: "[]"
        set(v) = prefs.edit().putString("bookmarks_json", v).apply()

    var queueJson: String
        get() = prefs.getString("queue_json", "[]") ?: "[]"
        set(v) = prefs.edit().putString("queue_json", v).apply()

    var quickRidePlaylistsJson: String
        get() = prefs.getString("quick_ride_playlists", DEFAULT_RIDE_PLAYLISTS) ?: DEFAULT_RIDE_PLAYLISTS
        set(v) = prefs.edit().putString("quick_ride_playlists", v).apply()

    // YouTube Premium Experience Pack
    var stableVolumeEnabled: Boolean
        get() = prefs.getBoolean("stable_volume", false)
        set(v) = prefs.edit().putBoolean("stable_volume", v).apply()

    var continueWatchingEnabled: Boolean
        get() = prefs.getBoolean("continue_watching", true)
        set(v) = prefs.edit().putBoolean("continue_watching", v).apply()

    var ambientModeEnabled: Boolean
        get() = prefs.getBoolean("ambient_mode", true)
        set(v) = prefs.edit().putBoolean("ambient_mode", v).apply()

    var bubbleEdgeRight: Boolean
        get() = prefs.getBoolean("bubble_edge_right", true)
        set(v) = prefs.edit().putBoolean("bubble_edge_right", v).apply()

    var bubbleYFraction: Float
        get() = prefs.getFloat("bubble_y_frac", 0.72f).coerceIn(0.12f, 0.88f)
        set(v) = prefs.edit().putFloat("bubble_y_frac", v.coerceIn(0.12f, 0.88f)).apply()

    fun toJsConfigJson(): String {
        val o = JSONObject()
        o.put("adBlock", adBlockEnabled)
        o.put("sponsorBlock", sponsorBlockEnabled)
        o.put("backgroundPlay", backgroundPlayEnabled)
        o.put("autoNext", autoNextEnabled)
        o.put("amoledBlack", amoledBlackEnabled)
        o.put("hideShorts", hideShorts)
        o.put("hideComments", hideComments)
        o.put("hideEndCards", hideEndCards)
        o.put("audioOnly", audioOnlyMode)
        o.put("monoMix", monoMixEnabled)
        o.put("continueWatching", continueWatchingEnabled)
        o.put("ambientMode", ambientModeEnabled)
        o.put("playbackRate", playbackRate.toDouble())
        o.put("preferredQuality", preferredQuality)
        o.put("blockedKeywords", blockedKeywords)
        return o.toString()
    }

    fun exportAllToJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("adBlockEnabled", adBlockEnabled)
        root.put("sponsorBlockEnabled", sponsorBlockEnabled)
        root.put("rydEnabled", rydEnabled)
        root.put("backgroundPlayEnabled", backgroundPlayEnabled)
        root.put("autoNextEnabled", autoNextEnabled)
        root.put("amoledBlackEnabled", amoledBlackEnabled)
        root.put("hideShorts", hideShorts)
        root.put("hideComments", hideComments)
        root.put("hideEndCards", hideEndCards)
        root.put("audioOnlyMode", audioOnlyMode)
        root.put("monoMixEnabled", monoMixEnabled)
        root.put("playbackRate", playbackRate.toDouble())
        root.put("eqPreset", eqPreset)
        root.put("loudnessGainMb", loudnessGainMb)
        root.put("blockedKeywords", blockedKeywords)
        root.put("autoPipEnabled", autoPipEnabled)
        root.put("shakeToSkipEnabled", shakeToSkipEnabled)
        root.put("breakReminderMinutes", breakReminderMinutes)
        root.put("helmetBluetoothName", helmetBluetoothName)
        root.put("autoResumeOnHelmetBt", autoResumeOnHelmetBt)
        root.put("volumeLongPressTrackControl", volumeLongPressTrackControl)
        root.put("speedAdaptiveVolume", speedAdaptiveVolume)
        root.put("voiceTimeIntervalMin", voiceTimeIntervalMin)
        root.put("lowBatteryVoiceAlert", lowBatteryVoiceAlert)
        root.put("bookmarks", JSONArray(bookmarksJson))
        root.put("queue", JSONArray(queueJson))
        root.put("quickRidePlaylists", JSONArray(quickRidePlaylistsJson))
        root.put("stableVolumeEnabled", stableVolumeEnabled)
        root.put("continueWatchingEnabled", continueWatchingEnabled)
        root.put("ambientModeEnabled", ambientModeEnabled)
        return root.toString(2)
    }

    fun importAllFromJson(jsonStr: String): Boolean {
        return try {
            val root = JSONObject(jsonStr)
            if (root.has("adBlockEnabled")) adBlockEnabled = root.getBoolean("adBlockEnabled")
            if (root.has("sponsorBlockEnabled")) sponsorBlockEnabled = root.getBoolean("sponsorBlockEnabled")
            if (root.has("rydEnabled")) rydEnabled = root.getBoolean("rydEnabled")
            if (root.has("backgroundPlayEnabled")) backgroundPlayEnabled = root.getBoolean("backgroundPlayEnabled")
            if (root.has("autoNextEnabled")) autoNextEnabled = root.getBoolean("autoNextEnabled")
            if (root.has("amoledBlackEnabled")) amoledBlackEnabled = root.getBoolean("amoledBlackEnabled")
            if (root.has("hideShorts")) hideShorts = root.getBoolean("hideShorts")
            if (root.has("hideComments")) hideComments = root.getBoolean("hideComments")
            if (root.has("hideEndCards")) hideEndCards = root.getBoolean("hideEndCards")
            if (root.has("audioOnlyMode")) audioOnlyMode = root.getBoolean("audioOnlyMode")
            if (root.has("monoMixEnabled")) monoMixEnabled = root.getBoolean("monoMixEnabled")
            if (root.has("playbackRate")) playbackRate = root.getDouble("playbackRate").toFloat()
            if (root.has("eqPreset")) eqPreset = root.getInt("eqPreset")
            if (root.has("loudnessGainMb")) loudnessGainMb = root.getInt("loudnessGainMb")
            if (root.has("blockedKeywords")) blockedKeywords = root.getString("blockedKeywords")
            if (root.has("autoPipEnabled")) autoPipEnabled = root.getBoolean("autoPipEnabled")
            if (root.has("shakeToSkipEnabled")) shakeToSkipEnabled = root.getBoolean("shakeToSkipEnabled")
            if (root.has("breakReminderMinutes")) breakReminderMinutes = root.getInt("breakReminderMinutes")
            if (root.has("helmetBluetoothName")) helmetBluetoothName = root.getString("helmetBluetoothName")
            if (root.has("autoResumeOnHelmetBt")) autoResumeOnHelmetBt = root.getBoolean("autoResumeOnHelmetBt")
            if (root.has("volumeLongPressTrackControl")) volumeLongPressTrackControl = root.getBoolean("volumeLongPressTrackControl")
            if (root.has("speedAdaptiveVolume")) speedAdaptiveVolume = root.getBoolean("speedAdaptiveVolume")
            if (root.has("voiceTimeIntervalMin")) voiceTimeIntervalMin = root.getInt("voiceTimeIntervalMin")
            if (root.has("lowBatteryVoiceAlert")) lowBatteryVoiceAlert = root.getBoolean("lowBatteryVoiceAlert")
            if (root.has("bookmarks")) bookmarksJson = root.getJSONArray("bookmarks").toString()
            if (root.has("queue")) queueJson = root.getJSONArray("queue").toString()
            if (root.has("quickRidePlaylists")) quickRidePlaylistsJson = root.getJSONArray("quickRidePlaylists").toString()
            if (root.has("stableVolumeEnabled")) stableVolumeEnabled = root.getBoolean("stableVolumeEnabled")
            if (root.has("continueWatchingEnabled")) continueWatchingEnabled = root.getBoolean("continueWatchingEnabled")
            if (root.has("ambientModeEnabled")) ambientModeEnabled = root.getBoolean("ambientModeEnabled")
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        val DEFAULT_RIDE_PLAYLISTS = """
            [
              {"name":"Nhạc Đi Đường Chill","url":"https://music.youtube.com/search?q=nhac+chill+di+duong"},
              {"name":"Nhạc Remix Tỉnh Ngủ","url":"https://music.youtube.com/search?q=nhac+remix+tinh+ngu"},
              {"name":"Podcast & Sách Nói","url":"https://m.youtube.com/results?search_query=podcast+sach+noi+tieng+viet"},
              {"name":"Tin Tức Sáng 24h","url":"https://m.youtube.com/results?search_query=tin+tuc+24h+hom+nay"}
            ]
        """.trimIndent()
    }
}
