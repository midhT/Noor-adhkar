package com.neo.browser.engine

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object ContentShield {

    private val blockedHosts = hashSetOf(
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "adservice.google.com", "google-analytics.com", "googletagmanager.com",
        "facebook.net", "connect.facebook.net", "ads.twitter.com",
        "analytics.tiktok.com", "amazon-adsystem.com", "criteo.com",
        "outbrain.com", "taboola.com", "pubmatic.com", "rubiconproject.com",
        "openx.net", "adnxs.com", "scorecardresearch.com", "quantserve.com",
        "hotjar.com", "mixpanel.com", "segment.io", "appsflyer.com",
        "adjust.com", "branch.io", "crashlytics.com", "sentry.io",
        "chartbeat.com", "newrelic.com", "optimizely.com", "zedo.com",
        "adsafeprotected.com", "moatads.com", "media.net", "revcontent.com",
        "mgid.com", "propellerads.com", "popads.net", "exoclick.com"
    )

    private val blockedKeywords = listOf(
        "/ads/", "/adserver", "/ad-banner", "/pagead/", "/tracker",
        "/pixel?", "/telemetry", "/metrics", "prebid", "analytics.js",
        "gtm.js", "fbevents.js", "adsbygoogle"
    )

    fun isBlocked(uri: Uri?): Boolean {
        val host = uri?.host?.lowercase() ?: return false
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) {
            return true
        }
        val fullUrl = uri.toString().lowercase()
        return blockedKeywords.any { fullUrl.contains(it) }
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    val shieldInjectionScript: String = """
        (function() {
            if (window.__neoShieldActive) return;
            window.__neoShieldActive = true;

            const style = document.createElement('style');
            style.id = 'neo-shield-css';
            style.textContent = `
                html, body {
                    overflow: auto !important;
                    position: static !important;
                    height: auto !important;
                }
                [class*="paywall" i], [id*="paywall" i],
                [class*="login-wall" i], [id*="login-wall" i],
                [class*="signup-modal" i], [class*="reg-wall" i],
                [class*="subscribe-modal" i], [class*="metered" i],
                [class*="cookie-banner" i], [id*="cookie-consent" i],
                [class*="gdpr" i], [id*="onetrust" i],
                ins.adsbygoogle, [id^="google_ads_"], [class*="ad-slot" i],
                [class*="sponsored-content" i], [data-ad-slot] {
                    display: none !important;
                    visibility: hidden !important;
                    opacity: 0 !important;
                    pointer-events: none !important;
                }
                article, main, [class*="article" i], [class*="story" i], [class*="content" i] {
                    filter: none !important;
                    -webkit-filter: none !important;
                    max-height: none !important;
                    overflow: visible !important;
                }
            `;
            (document.head || document.documentElement).appendChild(style);

            function unlockOverlays() {
                document.documentElement.style.setProperty('overflow', 'auto', 'important');
                document.body && document.body.style.setProperty('overflow', 'auto', 'important');

                const candidates = document.querySelectorAll('div, section, aside, dialog');
                for (let i = 0; i < candidates.length; i++) {
                    const el = candidates[i];
                    const cs = window.getComputedStyle(el);
                    if ((cs.position === 'fixed' || cs.position === 'sticky') && parseInt(cs.zIndex || '0', 10) >= 900) {
                        const txt = (el.innerText || '').toLowerCase();
                        const hit = txt.includes('subscribe') || txt.includes('sign in') ||
                                    txt.includes('log in') || txt.includes('create an account') ||
                                    txt.includes('continue reading') || txt.includes('paywall') ||
                                    txt.includes('ad blocker') || txt.includes('accept cookies');
                        if (hit && el.offsetHeight > 120) {
                            el.remove();
                        }
                    }
                }
            }

            Object.defineProperty(document, 'hidden', { get: () => false });
            Object.defineProperty(document, 'visibilityState', { get: () => 'visible' });
            document.addEventListener('visibilitychange', e => e.stopImmediatePropagation(), true);

            unlockOverlays();
            const observer = new MutationObserver(() => unlockOverlays());
            if (document.body) {
                observer.observe(document.body, { childList: true, subtree: true });
            }
        })();
    """.trimIndent()
}
