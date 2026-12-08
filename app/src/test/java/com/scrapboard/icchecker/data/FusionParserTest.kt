package com.scrapboard.icchecker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class FusionParserTest {

    // Shape of /v1/catalog/products/KLMAG1JETD-B041 as seen on 8 Dec 2026 (trimmed).
    private val emmc = """
        {"productId": 123, "mpn": "KLMAG1JETD-B041",
         "name": "Flash Card 16G-bytes 1.8V/3.3V Embedded MMC 153-Pin FBGA",
         "description": "Flash Card 16G-bytes|Res Thick Film 0603 0 Ohm Pad SMD T/R",
         "manufacturer": {"id": 141, "name": "Samsung", "code": "SAM"},
         "category": {"id": 1, "name": "NAND", "breadcrumb": "Semiconductors > Integrated Circuits (ICs) > Memory Components > Flash > NAND"},
         "attributes": [
           {"name": "Case/Package", "value": "FBGA"}, {"name": "Number of Pins", "value": "153"},
           {"name": "Interface", "value": "eMMC 5.1"}, {"name": "Memory Type", "value": "MLC NAND Flash"},
           {"name": "Memory Size", "value": "16GB"}, {"name": "Max Frequency", "value": "200MHz"},
           {"name": "Operating Supply Voltage", "value": "1.8V, 3.3V"},
           {"name": "Min Operating Temperature", "value": "-25°C"}, {"name": "Max Operating Temperature", "value": "85°C"}
         ]}
    """.trimIndent()

    // Shape of /v1/catalog/products/H54G56CYRBX247, with specs only in productInfo strings.
    private val ram = """
        {"productId": 4259910, "mpn": "H54G56CYRBX247",
         "name": "LPDDR4X 4GB x 64 1.8V 4266MHz -25°C~85°C FBGA-200",
         "manufacturer": {"id": 147, "name": "SK Hynix", "code": "HYNIX"},
         "category": {"id": 1380, "name": "LPDDR"},
         "productInfo": ["Case/Package:FBGA", "Number of Pins:200", "Memory Technology:LPDDR4X", "Memory Size:4GB"]}
    """.trimIndent()

    @Test fun emmcBecomesNc16() {
        val c = FusionParser.product(emmc)!!
        assertEquals("KLMAG1JETD-B041", c.icCode)
        assertEquals("eMMC", c.family)
        assertEquals("eMMC 5.1", c.memoryType)
        assertEquals("16GB", c.storage)
        assertEquals("Samsung", c.manufacturer)
        assertEquals(153, c.pinCount)
        assertEquals("MLC", c.nandType)
        assertEquals("NC16", c.rom.badge)
        assertEquals(IcChip.SOURCE_FUSION, c.source)
        assertEquals("https://www.fusionww.com/shop/product/123/KLMAG1JETD-B041", c.url)
    }

    @Test fun ramOnlyChipHasRamBadge() {
        val c = FusionParser.product(ram)!!
        assertEquals("RAM", c.family)
        assertEquals("4GB", c.ram)
        assertEquals("", c.storage)
        assertNull(c.rom.group)
        assertEquals("RAM 4GB", c.rom.badge)
    }

    @Test fun emcpAndUfsFamilies() {
        val emcp = """{"mpn":"KMQE60013M-B318","name":"eMCP 16GB+2GB","attributes":[{"name":"Interface","value":"eMMC 5.1"},{"name":"Memory Size","value":"16GB"}]}"""
        assertEquals("CODED A1", FusionParser.product(emcp)!!.rom.badge)
        val ufs = """{"mpn":"KLUDG4UHDB-B2D1","name":"UFS 3.1 128GB","attributes":[{"name":"Interface","value":"UFS 3.1"},{"name":"Memory Size","value":"128GB"}]}"""
        assertEquals("NC128", FusionParser.product(ufs)!!.rom.badge)
    }

    @Test fun nonMemoryPartsAreSkipped() {
        assertNull(FusionParser.product("""{"mpn":"RC0603","name":"Res Thick Film 0603 0 Ohm","attributes":[]}"""))
        assertNull(FusionParser.product("{}"))
    }

    @Test fun searchPicksMatchingPartsFirst() {
        val json = """{"data":[{"mpn":"KLMAG1JETD-B041006"},{"mpn":"XKLMAG1JETD"},{"mpn":"KLMAG1JETD-B041"},{"mpn":"OTHER"}]}"""
        assertEquals(
            listOf("KLMAG1JETD-B041", "KLMAG1JETD-B041006", "XKLMAG1JETD"),
            FusionParser.searchMpns(json, "klmag1jetd"),
        )
        assertEquals(emptyList<String>(), FusionParser.searchMpns("{}", "X"))
    }

    /** Runs on GitHub against Fusion's real answers, downloaded by the build just before the tests. */
    @Test fun liveFusionAnswers() {
        val dir = File("src/test/resources/live")
        assumeTrue("live answers not downloaded", File(dir, "klmag.json").exists())
        val emmcLive = FusionParser.product(File(dir, "klmag.json").readText())
        assertNotNull("KLMAG1JETD-B041 should parse", emmcLive)
        assertEquals("NC16", emmcLive!!.rom.badge)
        val ramLive = FusionParser.product(File(dir, "h54g.json").readText())
        assertNotNull("H54G56CYRBX247 should parse", ramLive)
        assertEquals("RAM 4GB", ramLive!!.rom.badge)
        val mpns = FusionParser.searchMpns(File(dir, "search.json").readText(), "KLMAG1JETD")
        assertEquals("KLMAG1JETD-B041", mpns.first())
    }
}
