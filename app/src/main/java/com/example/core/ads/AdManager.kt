package com.example.core.ads

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object AdConfig {
    const val AD_DIRECT_URL = "https://asiafilm.org/4/60497e9f96d142334c56f9aa8b8ea220"
    const val AD_ZONE_ID = "32841069"
    const val DISPLAY_FREQUENCY_PERCENT = 50
}

data class SponsoredAdOffer(
    val title: String,
    val subtitle: String,
    val destinationUrl: String,
    val displayHost: String,
    val zoneId: String = AdConfig.AD_ZONE_ID,
    val impressionRecorded: Boolean = false
)

/**
 * Coordinates 50%-cadence real ad placements across the app and resolves live
 * sponsored offer metadata over HTTPS without spawning an unstable in-process WebView renderer.
 */
class AdDisplayController {
    private var transitionCount = 0

    private val _showHalfSheetAd = MutableStateFlow(false)
    val showHalfSheetAd: StateFlow<Boolean> = _showHalfSheetAd.asStateFlow()

    private val _totalImpressionsRequested = MutableStateFlow(0)
    val totalImpressionsRequested: StateFlow<Int> = _totalImpressionsRequested.asStateFlow()

    fun shouldShowInlineSlot(slotKey: String): Boolean {
        return slotKey == SLOT_HOME || slotKey == SLOT_MEMORIES
    }

    fun onTabTransition(route: String) {
        transitionCount++
        // Strict 50% cadence on tab transitions (every 2nd switch)
        if (transitionCount % 2 == 0) {
            _showHalfSheetAd.value = true
            _totalImpressionsRequested.value += 1
        }
    }

    fun recordInlineImpression() {
        _totalImpressionsRequested.value += 1
    }

    fun dismissHalfSheetAd() {
        _showHalfSheetAd.value = false
    }

    suspend fun fetchSponsoredOffer(isArabic: Boolean): SponsoredAdOffer = withContext(Dispatchers.IO) {
        val fallbackTitle = if (isArabic) "عرض مموّل خاص" else "Featured Sponsored Offer"
        val fallbackSub = if (isArabic) {
            "شاهد أحدث العروض الترويجية عبر شريك جذوري الإعلاني (منطقة #${AdConfig.AD_ZONE_ID})"
        } else {
            "Explore featured partner promotions (Ad Zone #${AdConfig.AD_ZONE_ID})"
        }
        var currentUrl = AdConfig.AD_DIRECT_URL
        var resolvedTitle: String? = null
        var resolvedDesc: String? = null
        var recorded = false

        try {
            var redirects = 0
            while (redirects < 4) {
                val parsed = URL(currentUrl)
                val conn = (parsed.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
                    )
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")?.trim()
                        if (!location.isNullOrBlank() &&
                            (location.startsWith("https://") || location.startsWith("http://"))
                        ) {
                            currentUrl = location
                            redirects++
                            recorded = true
                            continue
                        }
                    }
                    if (code in 200..299) {
                        recorded = true
                        val body = conn.inputStream.bufferedReader().use { reader ->
                            val buf = CharArray(32_768)
                            val read = reader.read(buf)
                            if (read > 0) String(buf, 0, read) else ""
                        }
                        resolvedTitle = extractTag(body, "<title>", "</title>")
                        resolvedDesc = extractMetaDescription(body)
                    }
                    break
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: Exception) {
            // Network unavailable or blocked: gracefully use localized sponsored card fallback
        }

        val host = try {
            URL(currentUrl).host.ifBlank { "asiafilm.org" }
        } catch (_: Exception) {
            "asiafilm.org"
        }

        SponsoredAdOffer(
            title = resolvedTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            subtitle = resolvedDesc?.takeIf { it.isNotBlank() } ?: fallbackSub,
            destinationUrl = currentUrl,
            displayHost = host,
            zoneId = AdConfig.AD_ZONE_ID,
            impressionRecorded = recorded
        )
    }

    private fun extractTag(html: String, startTag: String, endTag: String): String? {
        val startIdx = html.indexOf(startTag, ignoreCase = true)
        if (startIdx == -1) return null
        val contentStart = startIdx + startTag.length
        val endIdx = html.indexOf(endTag, contentStart, ignoreCase = true)
        if (endIdx <= contentStart) return null
        return html.substring(contentStart, endIdx)
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(100)
    }

    private fun extractMetaDescription(html: String): String? {
        val regex = Regex(
            """<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()?.take(180)
    }

    companion object {
        const val SLOT_HOME = "home"
        const val SLOT_MEMORIES = "memories"
    }
}
