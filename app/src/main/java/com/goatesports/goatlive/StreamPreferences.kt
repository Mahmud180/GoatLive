package com.goatesports.goatlive

import android.content.Context

/**
 * Holds all configurable stream settings.
 * bitrate is in bps (bits per second), e.g. 2_000_000 = 2000 kbps
 */
data class StreamConfig(
    val fullUrl: String,      // e.g. "rtmp://194.233.74.161/live/ZD.SHUVO"
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Int,         // bps
    val keyframeInterval: Int // seconds (always 2)
) {
    fun resolutionLabel(): String = "${height}p"
    fun bitrateKbps(): Int = bitrate / 1000
}

class StreamPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("goat_live_prefs", Context.MODE_PRIVATE)

    companion object {
        // Resolution keys
        const val RES_480P  = "480p"
        const val RES_720P  = "720p"
        const val RES_1080P = "1080p"

        // Network quality keys
        const val NET_WEAK   = "weak"
        const val NET_NORMAL = "normal"
        const val NET_GOOD   = "good"

        // SharedPreferences keys
        private const val KEY_STREAM_URL = "stream_url"   // full rtmp://.../.../KEY
        private const val KEY_RESOLUTION = "resolution"
        private const val KEY_NETWORK    = "network"

        /**
         * Bitrate table (bps).
         *
         * 480p  (854×480):
         *   Weak   → 800 kbps
         *   Normal → 1200 kbps
         *   Good   → 1500 kbps
         *
         * 720p  (1280×720):
         *   Weak   → 1500 kbps
         *   Normal → 2000 kbps  ← tournament default
         *   Good   → 2500 kbps
         *
         * 1080p (1920×1080):
         *   Weak   → 3000 kbps
         *   Normal → 4000 kbps
         *   Good   → 5000 kbps
         */
        fun bitrateFor(resolution: String, network: String): Int = when (resolution) {
            RES_480P -> when (network) {
                NET_WEAK -> 800_000
                NET_GOOD -> 1_500_000
                else     -> 1_200_000
            }
            RES_1080P -> when (network) {
                NET_WEAK -> 3_000_000
                NET_GOOD -> 5_000_000
                else     -> 4_000_000
            }
            else -> when (network) { // 720p default
                NET_WEAK -> 1_500_000
                NET_GOOD -> 2_500_000
                else     -> 2_000_000
            }
        }

        fun dimensionsFor(resolution: String): Pair<Int, Int> = when (resolution) {
            RES_480P  -> Pair(854, 480)
            RES_1080P -> Pair(1920, 1080)
            else      -> Pair(1280, 720)
        }
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    /** Returns the full stream URL exactly as the player pasted it */
    fun getStreamUrl(): String   = prefs.getString(KEY_STREAM_URL, "") ?: ""
    fun getResolution(): String  = prefs.getString(KEY_RESOLUTION, RES_720P) ?: RES_720P
    fun getNetworkQuality(): String = prefs.getString(KEY_NETWORK, NET_NORMAL) ?: NET_NORMAL

    /** Builds a StreamConfig from current preferences */
    fun getStreamConfig(): StreamConfig {
        val res = getResolution()
        val net = getNetworkQuality()
        val (w, h) = dimensionsFor(res)
        return StreamConfig(
            fullUrl          = getStreamUrl(),
            width            = w,
            height           = h,
            fps              = 30,
            bitrate          = bitrateFor(res, net),
            keyframeInterval = 2
        )
    }

    // ── Setters ──────────────────────────────────────────────────────────────

    fun saveStreamUrl(url: String)      = prefs.edit().putString(KEY_STREAM_URL, url.trim()).apply()
    fun saveResolution(res: String)     = prefs.edit().putString(KEY_RESOLUTION, res).apply()
    fun saveNetworkQuality(net: String) = prefs.edit().putString(KEY_NETWORK, net).apply()

    /** Returns true if a valid-looking RTMP URL has been set */
    fun isConfigured(): Boolean = getStreamUrl().startsWith("rtmp://")
}
