package com.scrapboard.icchecker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Where the chip list comes from:
 *  1. ic_codes.json in the app's private storage, written by the last successful sync;
 *  2. otherwise the copy bundled in assets (167 codes, pulled 7 Dec 2026).
 *
 * Online, the data comes from the same endpoints the website uses:
 *  - /ic-checker/browse?page=N             HTML list of every code (48 per page)
 *  - /ic-checker/search?code=<IC code>     JSON with the full record for one code
 */
class IcRepository(private val context: Context) {

    private val cacheFile get() = File(context.filesDir, CACHE_NAME)

    suspend fun loadLocal(): List<IcChip> = withContext(Dispatchers.IO) {
        val text = cacheFile.takeIf { it.exists() && it.length() > 0 }?.readText()
            ?: context.assets.open(CACHE_NAME).bufferedReader().use { it.readText() }
        runCatching { IcChip.listFromJson(text) }.getOrElse {
            // A broken cache should never leave the app empty: fall back to the bundled copy.
            cacheFile.delete()
            IcChip.listFromJson(context.assets.open(CACHE_NAME).bufferedReader().use { r -> r.readText() })
        }
    }

    suspend fun save(list: List<IcChip>) = withContext(Dispatchers.IO) {
        val tmp = File(context.filesDir, "$CACHE_NAME.tmp")
        tmp.writeText(IcChip.listToJson(list))
        tmp.renameTo(cacheFile)
    }

    /** Looks up one code on the website. Returns null when the site has no match. */
    suspend fun lookupOnline(code: String): IcChip? = withContext(Dispatchers.IO) {
        val body = httpGet("$BASE/ic-checker/search?code=${URLEncoder.encode(code.trim(), "UTF-8")}", json = true)
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return@withContext null
        val o = JSONObject(trimmed)
        if (!o.optBoolean("found", false)) return@withContext null
        o.optJSONObject("data")?.let { IcChip.fromJson(it) }
    }

    /**
     * Downloads the full list again: walks the browse pages for every code, then fetches each record.
     * [onProgress] receives (done, total). Codes that fail to load are kept from [existing].
     */
    suspend fun syncAll(
        existing: List<IcChip>,
        onProgress: (Int, Int) -> Unit,
    ): List<IcChip> = withContext(Dispatchers.IO) {
        val codes = linkedSetOf<String>()
        var page = 1
        while (page <= MAX_PAGES) {
            val html = httpGet("$BASE/ic-checker/browse?page=$page", json = false)
            val found = CODE_LINK.findAll(html)
                .map { it.groupValues[1] }
                .filter { it.lowercase() !in RESERVED_PATHS }
                .map { it.uppercase() }
                .toList()
            if (!codes.addAll(found)) break // page added nothing new: past the last page
            page++
        }
        if (codes.isEmpty()) error("The website returned no IC codes.")

        val old = existing.associateBy { it.icCode }
        val gate = Semaphore(PARALLEL_REQUESTS)
        var done = 0
        val fresh = coroutineScope {
            codes.map { code ->
                async {
                    gate.withPermit {
                        val chip = runCatching { lookupOnline(code) }.getOrNull() ?: old[code]
                        synchronized(this@IcRepository) { done++; onProgress(done, codes.size) }
                        chip
                    }
                }
            }.awaitAll().filterNotNull()
        }
        // Keep codes we know that the site no longer lists, so a sync never loses data.
        val merged = (fresh + existing.filter { e -> fresh.none { it.icCode == e.icCode } })
            .distinctBy { it.icCode }
        save(merged)
        merged
    }

    private fun httpGet(url: String, json: Boolean): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "ScrapboardICChecker/1.0 (Android)")
        conn.setRequestProperty("Accept", if (json) "application/json" else "text/html")
        if (json) conn.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code from $url")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val BASE = "https://getinmobiles.com"
        private const val CACHE_NAME = "ic_codes.json"
        private const val MAX_PAGES = 50
        private const val PARALLEL_REQUESTS = 4

        /** Matches links to a chip page, absolute or relative: /ic-checker/<slug>. */
        private val CODE_LINK =
            Regex("""href="(?:https?://(?:www\.)?getinmobiles\.com)?/ic-checker/([A-Za-z0-9._\-]+)"""")
        private val RESERVED_PATHS = setOf("browse", "search", "suggest")
    }
}
