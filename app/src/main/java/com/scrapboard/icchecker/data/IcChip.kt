package com.scrapboard.icchecker.data

import org.json.JSONArray
import org.json.JSONObject

/** One storage IC as returned by getinmobiles.com/ic-checker/search (the "data" object). */
data class IcChip(
    val icCode: String,
    val storage: String,
    val ram: String?,
    val ramType: String?,
    val memoryType: String,
    val family: String,
    val manufacturer: String,
    val packageType: String?,
    val pinCount: Int?,
    val interfaceSpeed: String?,
    val nandType: String?,
    val voltage: String?,
    val temperatureRange: String?,
    val dimensions: String?,
    val verified: Boolean,
    val description: String?,
    val url: String?,
    /** Where this record came from: the app's own list, or Fusion Worldwide's public API. */
    val source: String = SOURCE_LOCAL,
) {
    /** Capacity in GB parsed from strings like "64GB" or "1TB"; 0 when unknown. */
    val storageGb: Int get() = parseGb(storage)

    /** CODED / NC grade for this chip (see [RomClassifier]). */
    val rom: RomClass get() = RomClassifier.classify(this)

    fun toJson(): JSONObject = JSONObject().apply {
        put("ic_code", icCode)
        put("storage", storage)
        put("ram", ram ?: JSONObject.NULL)
        put("ram_type", ramType ?: JSONObject.NULL)
        put("type", memoryType)
        put("category", family)
        put("manufacturer", manufacturer)
        put("package", packageType ?: JSONObject.NULL)
        put("pin_count", pinCount ?: JSONObject.NULL)
        put("interface_speed", interfaceSpeed ?: JSONObject.NULL)
        put("nand_type", nandType ?: JSONObject.NULL)
        put("voltage", voltage ?: JSONObject.NULL)
        put("temperature_range", temperatureRange ?: JSONObject.NULL)
        put("dimensions", dimensions ?: JSONObject.NULL)
        put("is_verified", verified)
        put("description", description ?: JSONObject.NULL)
        put("url", url ?: JSONObject.NULL)
        put("source", source)
    }

    companion object {
        const val SOURCE_LOCAL = "local"
        const val SOURCE_FUSION = "fusion"

        fun parseGb(s: String): Int {
            val m = Regex("""(\d+(?:\.\d+)?)\s*(GB|TB)""", RegexOption.IGNORE_CASE).find(s) ?: return 0
            val n = m.groupValues[1].toDouble()
            return if (m.groupValues[2].equals("TB", true)) (n * 1024).toInt() else n.toInt()
        }

        fun fromJson(o: JSONObject): IcChip {
            fun str(k: String): String? =
                if (o.isNull(k)) null else o.optString(k).trim().takeIf { it.isNotEmpty() }

            val type = str("type") ?: ""
            return IcChip(
                icCode = str("ic_code")?.uppercase() ?: "",
                storage = str("storage") ?: "",
                ram = str("ram"),
                ramType = str("ram_type"),
                memoryType = type,
                // Older records may lack "category"; derive it from the memory type ("eMCP (eMMC+LPDDR3)" -> "eMCP").
                family = str("category") ?: type.substringBefore(' '),
                manufacturer = str("manufacturer") ?: "Unknown",
                packageType = str("package"),
                pinCount = if (o.isNull("pin_count")) null else o.optInt("pin_count").takeIf { it > 0 },
                interfaceSpeed = str("interface_speed"),
                nandType = str("nand_type"),
                voltage = str("voltage"),
                temperatureRange = str("temperature_range"),
                dimensions = str("dimensions"),
                verified = o.optBoolean("is_verified", false),
                description = str("description"),
                url = str("url"),
                source = str("source") ?: SOURCE_LOCAL,
            )
        }

        fun listFromJson(text: String): List<IcChip> {
            val arr = JSONArray(text)
            return (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
                .filter { it.icCode.isNotEmpty() }
        }

        fun listToJson(list: List<IcChip>): String =
            JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
    }
}
