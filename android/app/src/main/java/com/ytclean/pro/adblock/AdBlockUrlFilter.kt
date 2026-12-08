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
        if (host.isEmpty()) return false
        return host.startsWith("accounts.google.") ||
            host.contains(".accounts.google.") ||
            host == "accounts.youtube.com" ||
            host.startsWith("myaccount.google.") ||
            host.startsWith("gds.google.") ||
            host.startsWith("consent.google.") ||
            host.endsWith(".gstatic.com") ||
            host == "gstatic.com" ||
            host == "apis.google.com" ||
            (host.contains(".google.") && (lower.contains("/servicelogin") || lower.contains("/checkcookie") || lower.contains("/setsid") || lower.contains("/signin") || lower.contains("/o/oauth")))
    }

    fun isInternalGoogleOrYouTubeHost(host: String): Boolean {
        val h = host.lowercase(Locale.US)
        return h == "youtube.com" ||
            h.endsWith(".youtube.com") ||
            h == "youtu.be" ||
            h == "google.com" ||
            h.endsWith(".google.com") ||
            h.contains(".google.") ||
            h == "gstatic.com" ||
            h.endsWith(".gstatic.com") ||
            h.endsWith(".googleapis.com") ||
            h.endsWith(".googleusercontent.com")
    }

    fun extractFallbackUrlFromIntentUri(intentUrl: String): String {
        val marker = "S.browser_fallback_url="
        val idx = intentUrl.indexOf(marker)
        if (idx >= 0) {
            val start = idx + marker.length
            val end = intentUrl.indexOf(';', start).let { if (it < 0) intentUrl.length else it }
            val encoded = intentUrl.substring(start, end)
            return try {
                java.net.URLDecoder.decode(encoded, "UTF-8")
            } catch (_: Throwable) {
                "https://m.youtube.com/"
            }
        }
        if (intentUrl.startsWith("intent://")) {
            val stripped = intentUrl.removePrefix("intent://")
            val hashIdx = stripped.indexOf("#Intent")
            val pathPart = if (hashIdx >= 0) stripped.substring(0, hashIdx) else stripped
            if (pathPart.contains("youtube.com") || pathPart.contains("youtu.be")) {
                return "https://$pathPart"
            }
        }
        return "https://m.youtube.com/"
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
