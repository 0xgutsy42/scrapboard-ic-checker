package com.scrapboard.icchecker.data

/**
 * Reads capacity and type straight from a chip's part number, using each maker's own numbering rules.
 * Every rule here is taken from the maker's datasheets or ordering tables; a field the rules don't
 * reliably give is left null rather than guessed, and the app then relies on its list.
 */
data class Decoded(
    val code: String,
    val manufacturer: String,
    /** eMMC, UFS, eMCP, uMCP, "eMCP/uMCP", or null when the part number doesn't say. */
    val family: String?,
    val storageGb: Int?,
    /** RAM in GB for multi-chip packages, when the part number gives it. */
    val ramGb: Double? = null,
    /** One line per part of the code that was read, e.g. "KLM = Samsung eMMC". */
    val notes: List<String>,
    /** Maker's own lookup page, for codes that can only be decoded there (Micron short codes). */
    val lookupUrl: String? = null,
) {
    val group: RomGroup? get() = family?.let { RomClassifier.groupOf(it.substringBefore('/')) }
    val rom: RomClass get() = RomClassifier.rom(group, storageGb ?: 0, gradeKnown = storageGb != null)

    /** Text describing the RAM, e.g. "2GB". */
    val ramText: String?
        get() = ramGb?.let { if (it % 1.0 == 0.0) "${it.toInt()}GB" else "${it}GB" }
}

object PartDecoder {

    private val SAMSUNG_SIZE = mapOf(
        "1G" to 1, "2G" to 2, "4G" to 4, "8G" to 8, "AG" to 16, "BG" to 32,
        "CG" to 64, "DG" to 128, "EG" to 256, "FG" to 512, "GG" to 1024,
    )
    private val HYNIX_EMMC_SIZE = mapOf('3' to 4, '4' to 8, '5' to 16, '6' to 32, '7' to 64, '8' to 128)
    private val KIOXIA_EMMC_SIZE = mapOf(
        "G5" to 4, "G6" to 8, "G7" to 16, "G8" to 32, "G9" to 64, "T0" to 128, "T1" to 256,
    )

    /** Upper-case, no spaces; keeps dashes because some makers put the size after one. */
    private fun clean(s: String) = s.uppercase().filter { it.isLetterOrDigit() || it == '-' }.trim('-')

    fun decode(raw: String): Decoded? {
        val c = clean(raw)
        if (c.length < 5) return null
        val flat = c.replace("-", "")
        return samsung(flat) ?: hynix(flat) ?: kioxia(flat) ?: kingston(c, flat) ?: foresee(c, flat)
            ?: biwin(flat) ?: sandisk(c) ?: micron(flat) ?: ymtc(flat) ?: generic(c, flat)
    }

    private fun samsung(c: String): Decoded? {
        if (!c.startsWith("K")) return null
        Regex("""^KL([MU])([0-9A-G]G)""").find(c)?.let { m ->
            val ufs = m.groupValues[1] == "U"
            val code = m.groupValues[2]
            val gb = SAMSUNG_SIZE[code]
            return Decoded(
                c, "Samsung", if (ufs) "UFS" else "eMMC", gb,
                notes = listOfNotNull(
                    "K = Samsung memory",
                    if (ufs) "LU = UFS storage" else "LM = eMMC storage (moviNAND)",
                    gb?.let { "$code = ${it}GB" } ?: "$code = size code not in Samsung's table",
                ),
            )
        }
        if (c.startsWith("KM") && c.length >= 8) {
            return Decoded(
                c, "Samsung", "eMCP/uMCP", null,
                notes = listOf(
                    "K = Samsung memory",
                    "KM = multi-chip package: storage and RAM in one chip (CODED)",
                    "Samsung doesn't put the capacity in a fixed spot for these: see your list",
                ),
            )
        }
        return null
    }

    private fun hynix(c: String): Decoded? {
        Regex("""^H26M(\d)""").find(c)?.let { m ->
            val d = m.groupValues[1][0]
            val gb = HYNIX_EMMC_SIZE[d]
            return Decoded(
                c, "SK Hynix", "eMMC", gb,
                notes = listOfNotNull(
                    "H = SK Hynix",
                    "26M = flash, e-NAND, MMC interface (eMMC)",
                    gb?.let { "$d = ${it}GB" } ?: "$d = size digit not in SK Hynix's table",
                ),
            )
        }
        if (c.startsWith("H28U")) {
            return Decoded(
                c, "SK Hynix", "UFS", null,
                notes = listOf("H = SK Hynix", "28U = UFS storage", "Size isn't readable from this code: see your list"),
            )
        }
        if (Regex("""^H9(TP|TQ|HP)""").containsMatchIn(c)) {
            return Decoded(
                c, "SK Hynix", "eMCP", null,
                notes = listOf(
                    "H = SK Hynix",
                    "9 = multi-chip package (MCP)",
                    "${c.substring(2, 4)} = eMCP: eMMC storage + LPDDR RAM (CODED)",
                    "Size isn't readable from this code: see your list",
                ),
            )
        }
        return null
    }

    private fun kioxia(c: String): Decoded? {
        Regex("""^THG[AB]M[A-Z]([GT]\d)""").find(c)?.let { m ->
            val code = m.groupValues[1]
            val gb = KIOXIA_EMMC_SIZE[code]
            return Decoded(
                c, "Kioxia / Toshiba", "eMMC", gb,
                notes = listOfNotNull(
                    "TH = Toshiba / Kioxia",
                    "G${c[3]}M = e-MMC module",
                    gb?.let { "$code = ${it}GB" } ?: "$code = size code not in Kioxia's table",
                ),
            )
        }
        if (Regex("""^THG(AF|AJ|JF)""").containsMatchIn(c)) {
            return Decoded(
                c, "Kioxia / Toshiba", "UFS", null,
                notes = listOf("TH = Toshiba / Kioxia", "${c.substring(3, 5)} = UFS storage", "Size isn't readable from this code: see your list"),
            )
        }
        return null
    }

    private fun kingston(c: String, flat: String): Decoded? {
        Regex("""^(\d{2})EM(?:CP)?(\d{2})""").find(flat)?.let { m ->
            val gb = m.groupValues[1].toInt()
            val ramGbit = m.groupValues[2].toInt()
            return Decoded(
                c, "Kingston", "eMCP", gb, ramGbit / 8.0,
                notes = listOf(
                    "${m.groupValues[1]} = ${gb}GB storage (eMMC)",
                    "EM = eMCP: storage and RAM in one chip (CODED)",
                    "${m.groupValues[2]} = ${ramGbit}Gb RAM = ${formatGb(ramGbit / 8.0)}",
                ),
            )
        }
        Regex("""^EMMC(\d{2,3})G""").find(flat)?.let { m ->
            val gb = m.groupValues[1].toInt()
            val brand = if (m.groupValues[1].length == 2) "Kingston" else "Unknown brand"
            return Decoded(c, brand, "eMMC", gb, notes = listOf("EMMC = eMMC storage", "${m.groupValues[1]}G = ${gb}GB"))
        }
        Regex("""^UFS(\d{2,3})G?""").find(flat)?.let { m ->
            val gb = m.groupValues[1].toInt()
            return Decoded(c, "Kingston", "UFS", gb, notes = listOf("UFS = UFS storage", "${m.groupValues[1]} = ${gb}GB"))
        }
        return null
    }

    private fun foresee(c: String, flat: String): Decoded? {
        Regex("""^FE([MU])D[A-Z]{2}(\d{3})G""").find(flat)?.let { m ->
            val ufs = m.groupValues[1] == "U"
            val gb = m.groupValues[2].toInt()
            return Decoded(
                c, "Longsys / FORESEE", if (ufs) "UFS" else "eMMC", gb,
                notes = listOf(
                    if (ufs) "FEUD = FORESEE UFS" else "FEMD = FORESEE eMMC",
                    "${m.groupValues[2]}G = ${gb}GB",
                ),
            )
        }
        Regex("""^(NCEM|FSEI)[A-Z0-9]*-(\d{1,3})G$""").find(c)?.let { m ->
            val gb = m.groupValues[2].toInt()
            return Decoded(c, "Longsys / FORESEE", "eMMC", gb, notes = listOf("${m.groupValues[1]} = FORESEE eMMC", "${gb}G = ${gb}GB"))
        }
        return null
    }

    private fun biwin(c: String): Decoded? {
        val m = Regex("""^BWCTA[A-Z0-9]*?(\d{1,3})G$""").find(c) ?: return null
        val gb = m.groupValues[1].toInt()
        return Decoded(c, "BIWIN", "eMMC", gb, notes = listOf("BWCTA = BIWIN eMMC", "${m.groupValues[1]}G = ${gb}GB"))
    }

    private fun sandisk(c: String): Decoded? {
        val m = Regex("""^SDIN[A-Z0-9]+-(\d{1,3})G$""").find(c) ?: return null
        val gb = m.groupValues[1].toInt()
        return Decoded(
            c, "SanDisk / WD", null, gb,
            notes = listOf(
                "SDIN = SanDisk iNAND",
                "-${gb}G = ${gb}GB",
                "iNAND is used for both eMMC and UFS, so the type comes from your list",
            ),
        )
    }

    private fun micron(c: String): Decoded? {
        Regex("""^MTFC(\d{1,4})G""").find(c)?.let { m ->
            val gb = m.groupValues[1].toInt()
            return Decoded(
                c, "Micron", null, gb,
                notes = listOf(
                    "MT = Micron, FC = flash + controller",
                    "${m.groupValues[1]}G = ${gb}GB",
                    "MTFC is used for both e.MMC and UFS, so the type comes from your list",
                ),
            )
        }
        // The 5-character code printed on Micron chips (FBGA code), e.g. JZ067 or NW133.
        if (Regex("""^(J[A-Z]|N[A-Z]|D9)[A-Z0-9]{3}$""").matches(c)) {
            return Decoded(
                c, "Micron", null, null,
                notes = listOf(
                    "This looks like a Micron FBGA code (the short code printed on the chip)",
                    "Micron's short codes follow no pattern: only Micron's own decoder can translate them",
                ),
                lookupUrl = "https://www.micron.com/support/fbga?fbga=$c",
            )
        }
        return null
    }

    private fun ymtc(c: String): Decoded? {
        val fam = when {
            c.startsWith("YMEC") -> "eMMC"
            c.startsWith("YMUS") -> "UFS"
            else -> return null
        }
        return Decoded(c, "YMTC", fam, null, notes = listOf("YM = YMTC", "${c.substring(2, 4)} = $fam storage", "Size isn't readable from this code: see your list"))
    }

    /** Codes from smaller brands that spell the type and size out, e.g. "EMMC064G-YCW6T". */
    private fun generic(c: String, flat: String): Decoded? {
        val fam = when {
            "EMCP" in flat -> "eMCP"
            "UMCP" in flat -> "uMCP"
            "EMMC" in flat -> "eMMC"
            flat.startsWith("UFS") -> "UFS"
            else -> return null
        }
        val gb = Regex("""(\d{2,3})G(?![B])""").find(flat)?.groupValues?.get(1)?.toInt()
        return Decoded(c, "Unknown brand", fam, gb, notes = listOfNotNull("$fam is written in the code", gb?.let { "${it}G = ${it}GB" }))
    }

    private fun formatGb(v: Double) = if (v % 1.0 == 0.0) "${v.toInt()}GB" else "${v}GB"

    /**
     * Where the part number and a list record disagree, e.g. "Part number says 64GB, list says 32GB".
     * Empty when they agree or the part number doesn't say.
     */
    fun conflicts(chip: IcChip): List<String> {
        val d = decode(chip.icCode) ?: return emptyList()
        val out = mutableListOf<String>()
        if (d.storageGb != null && chip.storageGb > 0 && d.storageGb != chip.storageGb) {
            out += "Part number says ${d.storageGb}GB, list says ${chip.storage}"
        }
        val dg = d.group
        val lg = chip.rom.group
        if (dg != null && lg != null && dg != lg) {
            out += "Part number says ${d.family}, list says ${chip.family}"
        }
        return out
    }
}
