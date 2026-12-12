package com.neo.browser.engine

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight WebView content filter. It intentionally blocks known ad/tracker
 * endpoints only; it does not bypass authentication, subscriptions or paywalls.
 * The rules are conservative because WebView does not expose a full browser
 * extension API and false positives can break ordinary pages.
 */
object ContentShield {
    private val blockedHosts = ConcurrentHashMap.newKeySet<String>().apply { addAll(setOf(
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
        "adsrvr.org", "adform.net", "adroll.com", "advertising.com",
        "amazon-adsystem.com", "criteo.com", "outbrain.com", "taboola.com",
        "pubmatic.com", "rubiconproject.com", "openx.net", "sharethrough.com",
        "casalemedia.com", "33across.com", "lijit.com",
        "scorecardresearch.com", "quantserve.com", "moatads.com",
        "adsafeprotected.com", "zedo.com", "media.net", "revcontent.com",
        "mgid.com", "propellerads.com", "popads.net", "exoclick.com",
        "trafficjunky.net", "smartadserver.com", "yieldmo.com", "taboola.com",
        "analytics.tiktok.com", "connect.facebook.net", "pixel.facebook.com",
        "bat.bing.com", "analytics.twitter.com", "static.ads-twitter.com",
        "hotjar.com", "mixpanel.com", "segment.io", "appsflyer.com",
        "adjust.com", "branch.io", "chartbeat.com", "newrelic.com",
        "optimizely.com", "clarity.ms"
    )) }


    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    /** Refreshes a maintained hosts-based ad/tracker list, retaining the last good copy offline. */
    suspend fun refreshHostList(context: Context): Int = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("neo_content_shield", Context.MODE_PRIVATE)
        val cached = prefs.getString("hosts", null)
        if (!cached.isNullOrBlank()) addHostsFile(cached)
        val lastUpdate = prefs.getLong("updated_at", 0L)
        if (System.currentTimeMillis() - lastUpdate < 24L * 60L * 60L * 1000L) {
            return@withContext blockedHosts.size
        }
        val request = Request.Builder()
            .url("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts")
            .header("User-Agent", "NeoBrowser-ContentShield/1.0")
            .build()
        runCatching {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Host list HTTP ${response.code}")
                response.body?.string() ?: error("Empty host list")
            }
        }.onSuccess { body ->
            addHostsFile(body)
            prefs.edit().putString("hosts", body).putLong("updated_at", System.currentTimeMillis()).apply()
        }
        blockedHosts.size
    }

    private fun addHostsFile(contents: String) {
        contents.lineSequence().forEach { raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(Regex("\\s+"))
            if (parts.size < 2) return@forEach
            parts.drop(1).forEach { domain ->
                val host = domain.lowercase().trimEnd('.')
                if (host.contains('.') && host.none { it.isWhitespace() } &&
                    host !in setOf("localhost", "localhost.localdomain", "local", "broadcasthost")) {
                    blockedHosts.add(host)
                }
            }
        }
    }

    private val blockedUrlFragments = listOf(
        "/pagead/", "/adsystem/", "/adserver/", "/ads/serve", "/prebid/",
        "/vast/", "/vpaid/", "doubleclick.net/", "googlesyndication.com/"
    )

    fun isBlocked(uri: Uri?, pageUrl: String? = null): Boolean {
        val host = uri?.host?.lowercase()?.trimEnd('.') ?: return false
        val pageHost = runCatching { Uri.parse(pageUrl).host?.lowercase()?.trimEnd('.') }.getOrNull()
        // Never block same-site resources based on a generic URL/path match.
        val isThirdParty = pageHost.isNullOrBlank() ||
            !(host == pageHost || host.endsWith(".$pageHost") || pageHost.endsWith(".$host"))
        if (!isThirdParty) return false
        var candidate = host
        while (candidate.isNotEmpty()) {
            if (blockedHosts.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }
        val url = uri.toString().lowercase()
        return blockedUrlFragments.any(url::contains)
    }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0))
    )

    /** Cosmetic filtering is limited to ad-labelled elements; no auth/paywall removal. */
    val shieldInjectionScript: String = """
        (function() {
          if (window.__neoAdCosmetics) return;
          window.__neoAdCosmetics = true;
          const selectors = [
            'ins.adsbygoogle', '[id^="google_ads_"]', '[id*="ad-container"]',
            '[class~="advertisement"]', '[class*=" ad-banner"]', '[class^="ad-banner"]',
            '[data-ad-slot]', '[data-ad-client]', 'iframe[src*="doubleclick.net"]',
            'iframe[src*="googlesyndication.com"]', '[aria-label="advertisement" i]',
            '[aria-label="sponsored" i]'
          ];
          const style = document.createElement('style');
          style.textContent = selectors.join(',') + '{display:none!important;visibility:hidden!important}';
          (document.head || document.documentElement).appendChild(style);
          const removeAds = () => {
            document.querySelectorAll(selectors.join(',')).forEach(el => el.remove());
          };
          removeAds();
          const observer = new MutationObserver(removeAds);
          observer.observe(document.documentElement, {childList:true, subtree:true});
        })();
    """.trimIndent()
}
