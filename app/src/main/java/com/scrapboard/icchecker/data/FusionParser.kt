package com.scrapboard.icchecker.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Turns Fusion Worldwide's public API answers into [IcChip] records.
 *
 * API: https://api.fusionww.com (free and open, no key)
 *  - GET /v1/search?q=CODE                 list of matching parts (mpn, manufacturer, category)
 *  - GET /v1/catalog/products/{mpn}         one part with its spec "attributes"
 *
 * Only the structured spec fields are read. The free-text description can hold
 * unrelated text, so it is never used to grade a chip.
 */
object FusionParser {

    /** Part numbers from a /v1/search answer, best match for [code] first. */
    fun searchMpns(json: String, code: String): List<String> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        val want = norm(code)
        val mpns = (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            item.optString("mpn").trim().takeIf { it.isNotEmpty() }
        }.distinct()
        return mpns
            .filter { norm(it).contains(want) }
            .sortedWith(compareBy({ !norm(it).startsWith(want) }, { it.length }, { it }))
    }

    /** One product from /v1/catalog/products/{mpn}. Returns null when it is not a memory chip. */
    fun product(json: String): IcChip? {
        val o = JSONObject(json)
        val mpn = o.optString("mpn").trim().ifEmpty { return null }
        val spec = specs(o)
        fun spec(vararg names: String): String? =
            names.firstNotNullOfOrNull { n -> spec.entries.firstOrNull { it.key.equals(n, true) }?.value }

        val name = o.optString("name").trim()
        val manufacturer = when (val m = o.opt("manufacturer")) {
            is JSONObject -> m.optString("name")
            is String -> m
            else -> null
        }?.trim()?.ifEmpty { null } ?: "Unknown"
        // Category and breadcrumb text, e.g. "... > Memory Components > Flash > NAND" or "... > RAM > LPDDR".
        val categoryText = listOf(o.opt("category"), o.opt("taxonomy")).joinToString(" ") { it?.toString() ?: "" }

        val iface = spec("Interface")
        val memoryTech = spec("Memory Technology")
        val memoryType = spec("Memory Type")
        val size = spec("Memory Size")
        val pins = spec("Number of Pins")?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() }

        // Look for the family in the structured fields and the part name, never the description.
        val text = listOf(iface, memoryTech, memoryType, name, categoryText).joinToString(" ").uppercase()
        val family = when {
            "UMCP" in text -> "uMCP"
            "EMCP" in text || ("MCP" in text && ("EMMC" in text || "EMBEDDED MMC" in text)) -> "eMCP"
            "UFS" in text -> "UFS"
            "EMMC" in text || "EMBEDDED MMC" in text -> "eMMC"
            "NAND" in text || "FLASH" in text -> return null // raw NAND: not graded in this app
            Regex("""\b(LP)?DDR\d?X?\b|SDRAM|> RAM\b|DRAM""").containsMatchIn(text) -> "RAM"
            else -> return null // not a phone memory chip (resistor, CPU, ...)
        }

        val isRam = family == "RAM"
        val packageText = listOfNotNull(spec("Case/Package"), pins?.toString()).joinToString("-").ifEmpty { null }
        val minT = spec("Min Operating Temperature")
        val maxT = spec("Max Operating Temperature")
        val nand = memoryType?.let { Regex("""\b(SLC|MLC|TLC|QLC)\b""", RegexOption.IGNORE_CASE).find(it)?.value?.uppercase() }

        return IcChip(
            icCode = mpn.uppercase(),
            storage = if (isRam) "" else size ?: "",
            ram = if (isRam) size else spec("RAM Size", "DRAM Size", "RAM Density"),
            ramType = if (isRam) memoryTech else spec("RAM Type", "DRAM Type"),
            memoryType = when {
                isRam -> memoryTech ?: "RAM"
                iface != null && family in iface -> iface
                else -> listOfNotNull(family, iface).distinct().joinToString(" ")
            },
            family = family,
            manufacturer = manufacturer,
            packageType = packageText,
            pinCount = pins,
            interfaceSpeed = listOfNotNull(iface, spec("Max Frequency", "Frequency")).joinToString(", ").ifEmpty { null },
            nandType = nand,
            voltage = spec("Operating Supply Voltage"),
            temperatureRange = if (minT != null && maxT != null) "$minT to $maxT" else null,
            dimensions = null,
            verified = false,
            description = name.ifEmpty { null },
            url = o.optLong("productId", 0L).takeIf { it > 0 }
                ?.let { "https://www.fusionww.com/shop/product/$it/$mpn" },
            source = IcChip.SOURCE_FUSION,
        )
    }

    /** Spec fields as name -> value, from "attributes" (objects) or "productInfo" ("Name:Value" strings). */
    private fun specs(o: JSONObject): Map<String, String> {
        val out = linkedMapOf<String, String>()
        o.optJSONArray("attributes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val k = a.optString("name").ifEmpty { a.optString("attributeName") }.trim()
                val v = a.optString("value").ifEmpty { a.optString("displayValue") }.trim()
                if (k.isNotEmpty() && v.isNotEmpty()) out.putIfAbsent(k, v)
            }
        }
        when (val info = o.opt("productInfo")) {
            is JSONArray -> for (i in 0 until info.length()) addPair(out, info.optString(i))
            is String -> info.split('\n', '|').forEach { addPair(out, it) }
            is JSONObject -> info.keys().forEach { k -> out.putIfAbsent(k, info.optString(k).trim()) }
        }
        return out
    }

    private fun addPair(out: MutableMap<String, String>, line: String) {
        val i = line.indexOf(':')
        if (i <= 0) return
        val k = line.substring(0, i).trim()
        val v = line.substring(i + 1).trim()
        if (k.isNotEmpty() && v.isNotEmpty()) out.putIfAbsent(k, v)
    }

    private fun norm(s: String) = s.uppercase().filter { it.isLetterOrDigit() }
}
