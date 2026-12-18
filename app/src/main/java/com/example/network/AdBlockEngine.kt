package com.example.network

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlockEngine {
    private val adHosts = hashSetOf(
        "doubleclick.net",
        "g.doubleclick.net",
        "googleads.g.doubleclick.net",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.co.id",
        "ads.google.com",
        "adsensecustomsearchads.com",
        "admob.com",
        "taboola.com",
        "cdn.taboola.com",
        "trc.taboola.com",
        "outbrain.com",
        "widgets.outbrain.com",
        "criteo.com",
        "static.criteo.net",
        "bidder.criteo.com",
        "pubmatic.com",
        "ads.pubmatic.com",
        "rubiconproject.com",
        "fastlane.rubiconproject.com",
        "openx.net",
        "adnxs.com",
        "ib.adnxs.com",
        "amazon-adsystem.com",
        "aax.amazon-adsystem.com",
        "moatads.com",
        "z.moatads.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "syndication.exoclick.com",
        "mgid.com",
        "jsc.mgid.com",
        "revcontent.com",
        "zedo.com",
        "advertising.com",
        "ads.yahoo.com",
        "adcolony.com",
        "applovin.com",
        "unityads.unity3d.com",
        "inmobi.com",
        "vungle.com",
        "smaato.net",
        "tapjoy.com",
        "mediavine.com",
        "adthrive.com",
        "sharethrough.com",
        "casalemedia.com",
        "indexww.com",
        "33across.com",
        "triplelift.com",
        "lijit.com",
        "sovrn.com",
        "bidswitch.net",
        "smartadserver.com",
        "teads.tv",
        "a.teads.tv",
        "yieldmo.com",
        "gumgum.com",
        "kargo.com"
    )

    private val trackerHosts = hashSetOf(
        "google-analytics.com",
        "www.google-analytics.com",
        "ssl.google-analytics.com",
        "googletagmanager.com",
        "scorecardresearch.com",
        "sb.scorecardresearch.com",
        "quantserve.com",
        "pixel.quantserve.com",
        "connect.facebook.net",
        "an.facebook.com",
        "hotjar.com",
        "static.hotjar.com",
        "script.hotjar.com",
        "mixpanel.com",
        "api.mixpanel.com",
        "segment.io",
        "api.segment.io",
        "cdn.segment.com",
        "amplitude.com",
        "api.amplitude.com",
        "chartbeat.com",
        "static.chartbeat.com",
        "appsflyer.com",
        "branch.io",
        "adjust.com",
        "newrelic.com",
        "bam.nr-data.net",
        "crazyegg.com",
        "mouseflow.com",
        "clarity.ms",
        "mc.yandex.ru",
        "bat.bing.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "analytics.tiktok.com",
        "omtrdc.net",
        "demdex.net"
    )

    private val adPathKeywords = listOf(
        "/pagead/",
        "/ads/js",
        "/adserver",
        "/ad_banner",
        "/popunder",
        "/prebid",
        "googlesyndication",
        "doubleclick.net",
        "adservice."
    )

    fun shouldBlock(url: String, adBlockEnabled: Boolean, strictTrackerBlock: Boolean): Boolean {
        if (!adBlockEnabled && !strictTrackerBlock) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val lowerUrl = url.lowercase()

        if (adBlockEnabled) {
            if (matchesDomainSet(host, adHosts)) return true
            if (adPathKeywords.any { lowerUrl.contains(it) }) return true
        }
        if (strictTrackerBlock && matchesDomainSet(host, trackerHosts)) {
            return true
        }
        return false
    }

    private fun matchesDomainSet(host: String, set: HashSet<String>): Boolean {
        if (host in set) return true
        var idx = host.indexOf('.')
        while (idx != -1) {
            val suffix = host.substring(idx + 1)
            if (suffix in set) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyBlockedResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("X-Veloce-Shield" to "Blocked"),
        ByteArrayInputStream(ByteArray(0))
    )

    const val COSMETIC_AD_HIDE_JS = """
        (function() {
            if (window.__veloceCosmeticApplied) return;
            window.__veloceCosmeticApplied = true;
            var style = document.createElement('style');
            style.textContent = `
                ins.adsbygoogle, [id^="google_ads_iframe"], [id^="div-gpt-ad"],
                .adsbygoogle, .ad-banner, .ad-container, .taboola-widget,
                .OUTBRAIN, [data-ad-slot], [aria-label="advertisement"] {
                    display: none !important;
                    height: 0 !important;
                    min-height: 0 !important;
                    visibility: hidden !important;
                }
            `;
            (document.head || document.documentElement).appendChild(style);
        })();
    """
}
