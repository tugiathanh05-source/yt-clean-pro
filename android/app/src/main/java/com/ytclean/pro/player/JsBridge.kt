package com.ytclean.pro.player

import android.webkit.JavascriptInterface

interface JsBridgeListener {
    fun onAdBlocked(delta: Int)
    fun onVideoChanged(videoId: String, url: String)
    fun onSponsorSkipped(category: String)
    fun onPlaybackState(
        playing: Boolean,
        title: String,
        channel: String,
        positionMs: Long,
        durationMs: Long,
        videoId: String
    )
    fun shouldAllowAutoResume(): Boolean = true
    fun onUnexpectedSystemPause() {}
}

class JsBridge(private val listener: JsBridgeListener) {

    @JavascriptInterface
    fun onAdBlocked(delta: Int) {
        listener.onAdBlocked(delta)
    }

    @JavascriptInterface
    fun onVideoChanged(videoId: String, url: String) {
        listener.onVideoChanged(videoId, url)
    }

    @JavascriptInterface
    fun onSponsorSkipped(category: String) {
        listener.onSponsorSkipped(category)
    }

    @JavascriptInterface
    fun onPlaybackState(
        playing: Boolean,
        title: String,
        channel: String,
        positionMs: Long,
        durationMs: Long,
        videoId: String
    ) {
        listener.onPlaybackState(playing, title, channel, positionMs, durationMs, videoId)
    }

    @JavascriptInterface
    fun shouldAllowAutoResume(): Boolean {
        return listener.shouldAllowAutoResume()
    }

    @JavascriptInterface
    fun onUnexpectedSystemPause() {
        listener.onUnexpectedSystemPause()
    }
}
