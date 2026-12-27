package com.ytclean.pro

import android.media.AudioAttributes
import android.media.AudioManager
import com.ytclean.pro.adblock.AdBlockUrlFilter
import com.ytclean.pro.adblock.RydClient
import com.ytclean.pro.adblock.SponsorBlockClient
import com.ytclean.pro.audio.AudioFocusController
import com.ytclean.pro.data.BookmarkAndQueueStore
import com.ytclean.pro.data.QueueItem
import com.ytclean.pro.data.RidePlaylist
import com.ytclean.pro.data.VideoBookmark
import com.ytclean.pro.player.SleepTimerManager
import com.ytclean.pro.rider.SpeedVolumeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreModulesUnitTest {

    @Test
    fun adBlockFilter_blocksAdsAndAllowsVideoStreamsAndGoogleLogin() {
        assertTrue(AdBlockUrlFilter.shouldBlock("https://googleads.g.doubleclick.net/pagead/id"))
        assertTrue(AdBlockUrlFilter.shouldBlock("https://m.youtube.com/youtubei/v1/log_event?key=123"))
        assertTrue(AdBlockUrlFilter.shouldBlock("https://www.youtube.com/api/stats/ads?adformat=1"))
        assertTrue(AdBlockUrlFilter.shouldBlock("https://rr1---sn.googlevideo.com/videoplayback?id=1&oad=1"))

        assertFalse(AdBlockUrlFilter.shouldBlock("https://rr1---sn.googlevideo.com/videoplayback?id=1&itag=140"))
        assertFalse(AdBlockUrlFilter.shouldBlock("https://www.youtube.com/api/stats/atr?ns=yt"))
        assertFalse(AdBlockUrlFilter.shouldBlock("https://accounts.google.com/v3/signin"))
        assertFalse(AdBlockUrlFilter.shouldBlock("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"))
        assertFalse(AdBlockUrlFilter.shouldBlock("https://googleads.g.doubleclick.net/pagead/id", adBlockEnabled = false))

        assertTrue(AdBlockUrlFilter.isGoogleAuthUrl("https://accounts.google.com/ServiceLogin?service=youtube"))
        assertTrue(AdBlockUrlFilter.isGoogleAuthUrl("https://accounts.google.com.vn/CheckCookie?continue=https://m.youtube.com/"))
        assertTrue(AdBlockUrlFilter.isGoogleAuthUrl("https://accounts.youtube.com/accounts/SetSID?ssdc=1"))
        assertTrue(AdBlockUrlFilter.isGoogleAuthUrl("https://myaccount.google.com/"))
        assertTrue(AdBlockUrlFilter.isGoogleAuthUrl("https://ssl.gstatic.com/accounts/static/login.js"))
        assertFalse(AdBlockUrlFilter.isGoogleAuthUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))

        assertTrue(AdBlockUrlFilter.isInternalGoogleOrYouTubeHost("accounts.google.com.vn"))
        assertTrue(AdBlockUrlFilter.isInternalGoogleOrYouTubeHost("m.youtube.com"))
        assertFalse(AdBlockUrlFilter.isInternalGoogleOrYouTubeHost("example.com"))

        val fb = AdBlockUrlFilter.extractFallbackUrlFromIntentUri(
            "intent://m.youtube.com/watch?v=abc#Intent;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2F;end"
        )
        assertEquals("https://m.youtube.com/", fb)
    }

    @Test
    fun sponsorBlock_hashPrefixAndSegmentParsing() {
        val prefix = SponsorBlockClient.sha256Prefix("dQw4w9WgXcQ", 4)
        assertEquals(4, prefix.length)

        val sampleJson = """
            [
              {
                "videoID": "dQw4w9WgXcQ",
                "segments": [
                  {"category": "outro", "segment": [180.0, 210.0]},
                  {"category": "sponsor", "segment": [15.5, 45.2]}
                ]
              }
            ]
        """.trimIndent()
        val segments = SponsorBlockClient.parseSegmentsForVideo(sampleJson, "dQw4w9WgXcQ")
        assertEquals(2, segments.size)
        assertEquals("sponsor", segments[0].category)
        assertEquals(15.5, segments[0].startSec, 0.01)
        assertEquals("outro", segments[1].category)
    }

    @Test
    fun rydClient_parsesAndFormatsDislikes() {
        val info = RydClient.parseDislikeJson("""{"likes":5000,"dislikes":12400,"rating":3.2}""")
        assertNotNull(info)
        assertEquals(12400L, info!!.dislikes)
        assertEquals("12.4K", RydClient.formatCompact(12400L))
        assertEquals("1.5M", RydClient.formatCompact(1_500_000L))
        assertEquals("420", RydClient.formatCompact(420L))
    }

    @Test
    fun sleepTimer_computesLinearFadeOutAndFormatsClock() {
        assertEquals(1.0f, SleepTimerManager.computeFadeScale(30_000L), 0.001f)
        assertEquals(0.5f, SleepTimerManager.computeFadeScale(5_000L), 0.001f)
        assertEquals(0.0f, SleepTimerManager.computeFadeScale(0L), 0.001f)
        assertEquals("05:30", SleepTimerManager.formatRemaining(330_000L))
        assertEquals("Tắt", SleepTimerManager.formatRemaining(0L))
    }

    @Test
    fun speedVolume_appliesHysteresisForMotorbikeSafety() {
        val maxVol = 15
        // Stopped at traffic light -> 0 boost
        assertEquals(0, SpeedVolumeController.computeBoostSteps(0f, 0, maxVol))
        // Cruising at 45 km/h -> mid boost (+1)
        val mid = SpeedVolumeController.computeBoostSteps(45f, 0, maxVol)
        assertTrue(mid >= 1)
        // Highway 70 km/h -> high boost (+3)
        val high = SpeedVolumeController.computeBoostSteps(70f, mid, maxVol)
        assertTrue(high >= 2 && high > mid)
        // Brief dip to 58 km/h -> retains high boost (hysteresis prevents jitter)
        assertEquals(high, SpeedVolumeController.computeBoostSteps(58f, high, maxVol))
        // Slowing down to traffic light (8 km/h) -> drops cleanly back to 0
        assertEquals(0, SpeedVolumeController.computeBoostSteps(8f, high, maxVol))
    }

    @Test
    fun bookmarkQueueAndRidePlaylists_roundTripJson() {
        val bookmarks = listOf(VideoBookmark("Lofi Mix", "https://m.youtube.com/watch?v=abc", 125))
        val bRestored = BookmarkAndQueueStore.parseBookmarks(BookmarkAndQueueStore.serializeBookmarks(bookmarks))
        assertEquals(1, bRestored.size)
        assertEquals(125, bRestored[0].timestampSec)

        val queue = listOf(QueueItem("Track 1", "https://music.youtube.com/watch?v=111"))
        val qRestored = BookmarkAndQueueStore.parseQueue(BookmarkAndQueueStore.serializeQueue(queue))
        assertEquals(1, qRestored.size)
        assertEquals("Track 1", qRestored[0].title)

        val rides = listOf(RidePlaylist("Nhạc Cao Tốc", "https://music.youtube.com/"))
        val rRestored = BookmarkAndQueueStore.parseRidePlaylists(BookmarkAndQueueStore.serializeRidePlaylists(rides))
        assertEquals(1, rRestored.size)
        assertEquals("Nhạc Cao Tốc", rRestored[0].name)
    }

    @Test
    fun audioFocus_detectsCallsAndOtherMediaApps() {
        // Phone call or VoIP mode immediately pauses and blocks auto-resume
        val inCall = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_IN_CALL,
            activeUsages = listOf(AudioAttributes.USAGE_MEDIA),
            ourAppPlaying = true
        )
        assertTrue(inCall.callActive)

        val voipUsage = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_NORMAL,
            activeUsages = listOf(AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_MEDIA),
            ourAppPlaying = true
        )
        assertTrue(voipUsage.callActive)

        // Competing external video/music app playing alongside us (>= 2 USAGE_MEDIA active streams)
        val competing = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_NORMAL,
            activeUsages = listOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_MEDIA),
            ourAppPlaying = true
        )
        assertFalse(competing.callActive)
        assertTrue(competing.otherMediaCompetingWhenPlaying)

        // When paused, another app still playing media blocks JS auto-resume
        val externalActive = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_NORMAL,
            activeUsages = listOf(AudioAttributes.USAGE_MEDIA),
            ourAppPlaying = false
        )
        assertTrue(externalActive.otherMediaActiveWhilePaused)

        // When paused, another app still playing music via isMusicActive also blocks JS auto-resume
        val externalMusicOnly = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_NORMAL,
            activeUsages = emptyList(),
            ourAppPlaying = false,
            isMusicActive = true
        )
        assertTrue(externalMusicOnly.otherMediaActiveWhilePaused)

        // Normal idle environment when paused allows background auto-resume guard
        val cleanIdle = AudioFocusController.classifyAudioEnvironment(
            audioMode = AudioManager.MODE_NORMAL,
            activeUsages = emptyList(),
            ourAppPlaying = false
        )
        assertFalse(cleanIdle.callActive)
        assertFalse(cleanIdle.otherMediaActiveWhilePaused)
    }
}
