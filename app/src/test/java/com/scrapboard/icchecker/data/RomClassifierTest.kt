package com.scrapboard.icchecker.data

import com.scrapboard.icchecker.ui.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomClassifierTest {

    private fun chip(code: String, storage: String, family: String, type: String = family) = IcChip(
        icCode = code, storage = storage, ram = null, ramType = null, memoryType = type, family = family,
        manufacturer = "Samsung (SEC)", packageType = null, pinCount = null, interfaceSpeed = null,
        nandType = null, voltage = null, temperatureRange = null, dimensions = null,
        verified = true, description = null, url = null,
    )

    @Test fun codedGrades() {
        val expected = mapOf("16GB" to "A1", "32GB" to "A2", "64GB" to "A3", "128GB" to "A4", "256GB" to "A5", "512GB" to "A6")
        for ((size, grade) in expected) {
            for (fam in listOf("eMCP", "uMCP")) {
                val r = chip("X", size, fam).rom
                assertEquals(RomGroup.CODED, r.group)
                assertEquals(grade, r.grade)
                assertEquals("CODED $grade", r.badge)
            }
        }
    }

    @Test fun ncGrades() {
        for (gb in listOf(16, 32, 64, 128, 256, 512)) {
            for (fam in listOf("eMMC", "UFS")) {
                val r = chip("X", "${gb}GB", fam).rom
                assertEquals(RomGroup.NC, r.group)
                assertEquals("NC$gb", r.grade)
                assertEquals("NC$gb", r.badge)
            }
        }
    }

    @Test fun smallChipsHaveNoGrade() {
        val nc = chip("X", "8GB", "eMMC").rom
        assertNull(nc.grade)
        assertEquals("NC 8GB", nc.badge)
        assertEquals("CODED 8GB", chip("X", "8GB", "eMCP").rom.badge)
    }

    @Test fun familyFromMemoryTypeWhenMissing() {
        val json = org.json.JSONObject(
            """{"ic_code":"kmqx60013m","storage":"64GB","type":"eMCP (eMMC+LPDDR4)","manufacturer":"Samsung (SEC)"}"""
        )
        val c = IcChip.fromJson(json)
        assertEquals("KMQX60013M", c.icCode)
        assertEquals("CODED A3", c.rom.badge)
    }

    @Test fun searchByCodeAndGrade() {
        val all = listOf(
            chip("KLMAG1JETD-B041", "16GB", "eMMC"),
            chip("KMQE60013M", "64GB", "eMCP"),
            chip("H9TQ64A8GTMC", "64GB", "eMCP"),
        )
        assertEquals(1, UiState.search(all, "klmag 1jetd").size)
        assertEquals(1, UiState.search(all, "B041").size)
        assertEquals(2, UiState.search(all, "A3").size)
        assertEquals(1, UiState.search(all, "NC16").size)
        assertTrue(UiState.search(all, "").size == 3)
    }
}
