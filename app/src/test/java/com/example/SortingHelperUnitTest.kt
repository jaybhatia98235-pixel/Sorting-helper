package com.example

import com.example.data.importexport.PostalTextRecordParser
import com.example.domain.model.PostalRecord
import com.example.domain.normalizer.PostalNormalizer
import com.example.domain.search.FuzzyMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class SortingHelperUnitTest {

    @Test
    fun `normalizer handles whitespace case devanagari digits and pin formatting`() {
        assertEquals("452001", PostalNormalizer.normalizePinCode(" 452 001 "))
        assertEquals("452001", PostalNormalizer.normalizePinCode("452001.0"))
        assertEquals("452001", PostalNormalizer.normalizePinCode("४५२००१"))
        assertTrue(PostalNormalizer.isValidPinCode("452001"))

        val a = PostalRecord(
            villageName = "  Badgaon  ",
            deliveryPostOffice = "Indore   GPO",
            accountOffice = "Indore HO",
            district = "Indore",
            pinCode = "452 001"
        )
        val b = PostalRecord(
            villageName = "badgaon",
            deliveryPostOffice = "INDORE GPO",
            accountOffice = "indore   ho",
            district = "indore",
            pinCode = "452001"
        )
        assertEquals(PostalNormalizer.dedupKey(a), PostalNormalizer.dedupKey(b))

        val c = b.copy(district = "Dewas")
        assertNotEquals(PostalNormalizer.dedupKey(a), PostalNormalizer.dedupKey(c))
    }

    @Test
    fun `fuzzy matcher tolerates minor spelling typos and voice postal suffixes`() {
        assertEquals("indore", FuzzyMatcher.extractCorePostalQuery("indore post office"))
        assertEquals("इंदौर", FuzzyMatcher.extractCorePostalQuery("इंदौर पोस्ट ऑफिस"))

        val sim = FuzzyMatcher.bestTokenSimilarity("indor", "indore")
        assertTrue("Expected Indor to match Indore with similarity >= 0.65, got $sim", sim >= 0.65f)

        val transposeSim = FuzzyMatcher.bestTokenSimilarity("indroe", "indore")
        assertTrue("Expected Indroe to match Indore with similarity >= 0.65, got $transposeSim", transposeSim >= 0.65f)

        val unrelatedSim = FuzzyMatcher.bestTokenSimilarity("indore", "bhopal")
        assertEquals(0f, unrelatedSim)
    }

    @Test
    fun `parser maps dynamic column order and ignores serial numbers`() {
        val lines = listOf(
            "Sr. No. | PIN Code | District | Account Office | Delivery PO | Village Name",
            "1 | 452 001 | Indore | Indore HO | Indore GPO | Rau",
            "2 | 453441 | Indore | Indore HO | Mhow SO | Kodriya"
        )
        val parsed = PostalTextRecordParser.parseLines(lines, fromOcr = false, idCounter = AtomicLong(0))
        assertEquals(2, parsed.drafts.size)
        assertEquals("Rau", parsed.drafts[0].villageName)
        assertEquals("Indore GPO", parsed.drafts[0].deliveryPostOffice)
        assertEquals("Indore HO", parsed.drafts[0].accountOffice)
        assertEquals("Indore", parsed.drafts[0].district)
        assertEquals("452001", parsed.drafts[0].pinCode)
    }

    @Test
    fun `parser handles Ratlam Division PDF with Name of Adjoining Village and blank district`() {
        val lines = listOf(
            "VILLAGE SORTING LIST OF RATLAM DIVISION",
            "Jhabua & Alirajpur Districts - Delivery Post Offices & Adjoining Villages",
            "Sr. No. | Delivery Post Office | Account Office | PIN Code | Name of Adjoining Village | District",
            "1 | Agral Bo | Meghnagar SO | 457779 | Fattipura",
            "2 | Agral Bo | Meghnagar SO | 457779 | Amlipathar | JHABUA",
            "Ratlam Division - Postal Sorting List | Page 1 of 42",
            "Sr. No. | Delivery Post Office | Account Office | PIN Code | Name of Adjoining Village | District",
            "43 | Kachaldara Bo | Meghnagar SO | 457779 | Khattama | JHABUA"
        )
        val parsed = PostalTextRecordParser.parseLines(lines, fromOcr = false, idCounter = AtomicLong(0))
        assertEquals(3, parsed.drafts.size)
        assertEquals("Fattipura", parsed.drafts[0].villageName)
        assertEquals("Agral Bo", parsed.drafts[0].deliveryPostOffice)
        assertEquals("Meghnagar SO", parsed.drafts[0].accountOffice)
        assertEquals("457779", parsed.drafts[0].pinCode)
        assertEquals("", parsed.drafts[0].district)

        assertEquals("Amlipathar", parsed.drafts[1].villageName)
        assertEquals("JHABUA", parsed.drafts[1].district)

        assertEquals("Khattama", parsed.drafts[2].villageName)
        assertEquals("Kachaldara Bo", parsed.drafts[2].deliveryPostOffice)
    }
}
