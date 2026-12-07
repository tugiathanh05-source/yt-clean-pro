package com.ytclean.pro.adblock

import android.content.Context

object JsEngineInjector {
    @Volatile
    private var cachedScript: String? = null

    fun loadEngineScript(context: Context): String {
        cachedScript?.let { return it }
        val loaded = context.assets.open("yt_clean_android.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
        cachedScript = loaded
        return loaded
    }
}
