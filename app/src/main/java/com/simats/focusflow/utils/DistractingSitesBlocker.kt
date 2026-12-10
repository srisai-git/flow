package com.simats.focusflow.utils

import android.content.Context
import android.net.Uri
import com.simats.focusflow.service.FocusTimerService
import com.simats.focusflow.ui.viewmodel.TimerMode

data class BlockedSiteMatch(
    val domain: String,
    val category: String
)

object DistractingSitesBlocker {
    private const val PREFS_NAME = "distracting_sites_blocker_prefs"
    private const val KEY_CUSTOM_SITES = "custom_blocked_sites"

    private val categorizedDomains: Map<String, List<String>> = mapOf(
        "Social Media" to listOf(
            "instagram.com", "facebook.com", "fb.com", "twitter.com", "x.com",
            "reddit.com", "snapchat.com", "tiktok.com", "threads.net",
            "pinterest.com", "linkedin.com", "tumblr.com", "quora.com", "discord.com"
        ),
        "Gaming" to listOf(
            "poki.com", "crazygames.com", "miniclip.com", "y8.com", "kongregate.com",
            "armorgames.com", "coolmathgames.com", "roblox.com", "epicgames.com",
            "steampowered.com", "twitch.tv", "chess.com", "lichess.org",
            "krunker.io", "slither.io", "agar.io"
        ),
        "Video & OTT" to listOf(
            "youtube.com", "youtu.be", "netflix.com", "primevideo.com", "hotstar.com",
            "jiocinema.com", "sonyliv.com", "zee5.com", "vimeo.com", "dailymotion.com"
        ),
        "Other Distractions" to listOf(
            "9gag.com", "imgur.com", "espncricinfo.com", "cricbuzz.com", "dream11.com",
            "amazon.in", "amazon.com", "flipkart.com", "myntra.com", "meesho.com"
        )
    )

    fun isStrictFocusActive(): Boolean {
        val state = FocusTimerService.timerStateFlow.value
        return state.isRunning && state.currentMode == TimerMode.FOCUS && state.isStrictFocus
    }

    fun getCustomBlockedSites(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_CUSTOM_SITES, emptySet()) ?: emptySet()
    }

    fun addCustomBlockedSite(context: Context, domain: String) {
        val clean = domain.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
        if (clean.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = getCustomBlockedSites(context).toMutableSet().apply { add(clean) }
        prefs.edit().putStringSet(KEY_CUSTOM_SITES, updated).apply()
    }

    fun removeCustomBlockedSite(context: Context, domain: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = getCustomBlockedSites(context).toMutableSet().apply { remove(domain.lowercase()) }
        prefs.edit().putStringSet(KEY_CUSTOM_SITES, updated).apply()
    }

    fun matchBlockedUrl(context: Context, rawUrl: String): BlockedSiteMatch? {
        if (!isStrictFocusActive()) return null
        val lowerUrl = rawUrl.trim().lowercase()
        val host = try {
            Uri.parse(lowerUrl).host?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }

        for ((category, domains) in categorizedDomains) {
            for (domain in domains) {
                if (host == domain || host.endsWith(".$domain") || lowerUrl.contains(domain)) {
                    return BlockedSiteMatch(domain = domain, category = category)
                }
            }
        }

        for (custom in getCustomBlockedSites(context)) {
            if (host == custom || host.endsWith(".$custom") || lowerUrl.contains(custom)) {
                return BlockedSiteMatch(domain = custom, category = "Custom Blocked")
            }
        }

        return null
    }
}
