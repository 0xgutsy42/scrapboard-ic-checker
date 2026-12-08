package com.scrapboard.icchecker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PartDecoderTest {

    private fun d(code: String) = PartDecoder.decode(code)!!

    /** Examples taken from the makers' own datasheets and ordering tables. */
    @Test fun makersOwnExamples() {
        // Samsung: KLM = eMMC, AG = 16GB, BG = 32GB, CG = 64GB; KLU = UFS.
        d("KLMAG1JETD-B041").let { assertEquals("eMMC", it.family); assertEquals(16, it.storageGb); assertEquals("NC16", it.rom.badge) }
        assertEquals(32, d("KLMBG4WEBC-B031").storageGb)
        assertEquals(64, d("KLMCG8WEBC-B031").storageGb)
        assertEquals(8, d("KLM8G1GEUF").storageGb)
        d("KLUDG4UHDB").let { assertEquals("UFS", it.family); assertEquals(128, it.storageGb) }
        // SK Hynix: H26M = eMMC; 6 = 32GB, 7 = 64GB.
        assertEquals(32, d("H26M62002JPR").storageGb)
        assertEquals(64, d("H26M78208CMRQ").storageGb)
        d("H9TQ26ADFTAC").let { assertEquals("eMCP", it.family); assertNull(it.storageGb); assertEquals("CODED", it.rom.badge) }
        // Kioxia: THGBM / THGAM = e-MMC; G5 = 4GB … G9 = 64GB.
        assertEquals(8, d("THGBMJG6C1LBAIL").storageGb)
        assertEquals(16, d("THGBMJG7C1LBAIL").storageGb)
        assertEquals(32, d("THGBMJG8C2LBAIL").storageGb)
        assertEquals(64, d("THGAMRG9T23BAIL").storageGb)
        assertEquals(4, d("THGBMDG5D1LBAIL").storageGb)
        // Kingston.
        assertEquals(16, d("EMMC16G-MW28-04B10").storageGb)
        assertEquals(4, d("EMMC04G-MT32").storageGb)
        d("16EM16-M4CTB29").let { assertEquals("eMCP", it.family); assertEquals(16, it.storageGb); assertEquals(2.0, it.ramGb!!, 0.0); assertEquals("CODED A1", it.rom.badge) }
        d("32EM16-M4JTQ0A").let { assertEquals(32, it.storageGb); assertEquals("CODED A2", it.rom.badge) }
        d("UFS128-CY14").let { assertEquals("UFS", it.family); assertEquals(128, it.storageGb) }
        // FORESEE / Longsys.
        assertEquals(16, d("FEMDNN016G-C9A43").storageGb)
        assertEquals(32, d("FEMDRW032G-88A19").storageGb)
        d("FEUDNN128G-C2H14").let { assertEquals("UFS", it.family); assertEquals("NC128", it.rom.badge) }
        assertEquals(16, d("NCEMAM8B-16G").storageGb)
        assertEquals(16, d("FSEIASOD-16G").storageGb)
        // BIWIN.
        assertEquals(64, d("BWCTASC21P64G").storageGb)
        assertEquals(32, d("BWCTASC11P32G").storageGb)
        // SanDisk and Micron full numbers: size yes, type no.
        d("SDINBDA4-16G").let { assertEquals(16, it.storageGb); assertNull(it.family) }
        d("MTFC16GAKAECN-4M").let { assertEquals(16, it.storageGb); assertNull(it.family) }
        // Micron short code: lookup link only.
        d("JZ067").let { assertNull(it.storageGb); assertEquals("https://www.micron.com/support/fbga?fbga=JZ067", it.lookupUrl) }
    }

    @Test fun notDecodable() {
        assertNull(PartDecoder.decode("A3"))
        assertNull(PartDecoder.decode("HELLO"))
        assertNull(PartDecoder.decode("12345"))
    }

    /** Compares the rules with every chip in the built-in list and writes a report for the build log. */
    @Test fun compareWithBuiltInList() {
        val list = IcChip.listFromJson(File("src/main/assets/ic_codes.json").readText())
        val lines = mutableListOf<String>()
        var agree = 0; var conflict = 0; var partial = 0; var none = 0
        for (chip in list.sortedWith(compareBy({ it.manufacturer }, { it.icCode }))) {
            val dec = PartDecoder.decode(chip.icCode)
            val c = PartDecoder.conflicts(chip)
            val status = when {
                dec == null -> { none++; "NOT DECODED" }
                c.isNotEmpty() -> { conflict++; "CONFLICT" }
                dec.storageGb == null || dec.family == null -> { partial++; "PARTIAL" }
                else -> { agree++; "AGREES" }
            }
            lines += "%-12s %-20s list: %-5s %-6s | code: %-9s %-6s %s".format(
                status, chip.icCode, chip.family, chip.storage,
                dec?.family ?: "-", dec?.storageGb?.let { "${it}GB" } ?: "-", c.joinToString("; "),
            )
        }
        val summary = "Total ${list.size}: $agree agree, $conflict conflict, $partial partial, $none not decoded"
        File("build").mkdirs()
        File("build/decoder-report.txt").writeText((listOf(summary, "") + lines).joinToString("\n"))
        assertNotNull(summary)
    }
}
