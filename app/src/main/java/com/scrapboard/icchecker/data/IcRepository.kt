package com.scrapboard.icchecker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Where chips come from, in order:
 *  1. The app's own list: ic_codes.json in private storage (bundled list plus every chip found online).
 *     On first run it is the copy bundled in assets.
 *  2. Fusion Worldwide's free public API, for codes not in the list (see [FusionParser]).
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

    /**
     * Looks a code up in Fusion Worldwide's catalog. Returns every memory chip whose part number
     * contains the code (up to [MAX_ONLINE_RESULTS]), best match first; empty when there is none.
     */
    suspend fun lookupOnline(code: String): List<IcChip> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(code.trim(), "UTF-8")
        val mpns = FusionParser.searchMpns(httpGet("$FUSION/v1/search?q=$q&per_page=20"), code)
        mpns.take(MAX_ONLINE_RESULTS).mapNotNull { mpn ->
            runCatching {
                val path = URLEncoder.encode(mpn, "UTF-8").replace("+", "%20")
                FusionParser.product(httpGet("$FUSION/v1/catalog/products/$path"))
            }.getOrNull()
        }
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "ScrapboardICChecker/1.1 (Android)")
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code == 404) return "{}"
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val FUSION = "https://api.fusionww.com"
        private const val CACHE_NAME = "ic_codes.json"
        private const val MAX_ONLINE_RESULTS = 5
    }
}
