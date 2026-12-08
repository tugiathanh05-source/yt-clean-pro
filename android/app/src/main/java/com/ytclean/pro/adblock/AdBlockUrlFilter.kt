package com.ytclean.pro.adblock

import android.net.Uri
import java.util.Locale

/**
 * Layer 1 Native Network Blocker for Android WebViewClient.shouldInterceptRequest().
 * Blocks ad, tracking, and telemetry requests before any mobile data is consumed,
 * while strictly allowing YouTube video/audio streams (googlevideo.com) and Google Auth.
 */
object AdBlockUrlFilter {

    private val BLOCKED_HOSTS = setOf(
        "doubleclick.net",
        "googleads.g.doubleclick.net",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "adservice.google.com",
        "adservice.google.com.vn",
        "ads.youtube.com",
        "s0.2mdn.net",
        "static.doubleclick.net",
        "fundingchoicesmessages.google.com",
        "imasdk.googleapis.com",
        "ade.googlesyndication.com"
    )

    private val BLOCKED_PATH_MARKERS = listOf(
        "/pagead/",
        "/ptracking",
        "/api/stats/ads",
        "/api/stats/atr",
        "/api/stats/qoe?adformat",
        "/youtubei/v1/log_event",
        "/youtubei/v1/ad_break",
        "/get_midroll_info",
        "/pcs/activeview",
        "/generate_204?ad",
        "/adview",
        "/ad_data_204"
    )

    private val ALLOW_HOSTS = setOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
        "gds.google.com",
        "gstatic.com",
        "ssl.gstatic.com",
        "googleusercontent.com",
        "fonts.googleapis.com",
        "apis.google.com",
        "googlevideo.com",
        "i.ytimg.com",
        "yt3.ggpht.com",
        "sponsor.ajay.app",
        "returnyoutubedislikeapi.com"
    )

    fun isGoogleAuthUrl(urlString: String?): Boolean {
        if (urlString.isNullOrBlank()) return false
        val lower = urlString.lowercase(Locale.US)
        val host = extractHostFallback(lower)
        return host == "accounts.google.com" ||
            host.endsWith(".accounts.google.com") ||
            host == "accounts.youtube.com" ||
            host == "myaccount.google.com" ||
            host == "gds.google.com" ||
            host.endsWith(".gstatic.com") ||
            host == "apis.google.com"
    }

    fun shouldBlock(urlString: String?, adBlockEnabled: Boolean = true): Boolean {
        if (!adBlockEnabled || urlString.isNullOrBlank()) return false
        val lower = urlString.lowercase(Locale.US)
        val uri = try {
            Uri.parse(lower)
        } catch (_: Throwable) {
            null
        }
        val host = uri?.host ?: extractHostFallback(lower)
        if (host.isEmpty()) return false

        // Never break Google login, thumbnails, video streams, or SponsorBlock/RYD
        for (allowed in ALLOW_HOSTS) {
            if (host == allowed || host.endsWith(".$allowed")) {
                // Only block explicit ad playback marker on googlevideo (never block normal ctier streams)
                if (allowed == "googlevideo.com" && lower.contains("&oad=")) {
                    return true
                }
                return false
            }
        }

        // Exact or subdomain match against ad hosts
        for (blocked in BLOCKED_HOSTS) {
            if (host == blocked || host.endsWith(".$blocked")) return true
        }

        // Path-based ad/telemetry markers on youtube/google hosts
        for (marker in BLOCKED_PATH_MARKERS) {
            if (lower.contains(marker)) return true
        }

        return false
    }

    private fun extractHostFallback(lowerUrl: String): String {
        val schemeIdx = lowerUrl.indexOf("://")
        val start = if (schemeIdx >= 0) schemeIdx + 3 else 0
        val end = lowerUrl.indexOfAny(charArrayOf('/', '?', '#'), start)
        val authority = if (end >= 0) lowerUrl.substring(start, end) else lowerUrl.substring(start)
        val colonIdx = authority.indexOf(':')
        return if (colonIdx >= 0) authority.substring(0, colonIdx) else authority
    }
}
