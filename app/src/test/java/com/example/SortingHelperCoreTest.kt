package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.importexport.PostalTextRecordParser
import com.example.data.local.SortingDatabase
import com.example.data.repository.PostalRepository
import com.example.domain.model.MatchTier
import com.example.domain.model.PostalRecord
import com.example.domain.normalizer.PostalNormalizer
import com.example.domain.search.UniversalSearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SortingHelperCoreTest {

    private lateinit var db: SortingDatabase
    private lateinit var repository: PostalRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SortingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val searchEngine = UniversalSearchEngine(db.postalRecordDao())
        repository = PostalRepository(db.postalRecordDao(), db.sortingListDao(), searchEngine)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `universal search ranks exact before partial before fuzzy on village name only`() = runBlocking {
        repository.replaceWithRecords(
            listOf(
                PostalRecord(
                    villageName = "Indore",
                    deliveryPostOffice = "UniqueDeliveryPoToken",
                    accountOffice = "UniqueAccountOfficeToken",
                    district = "MalwaRegionX",
                    pinCode = "452001"
                ),
                PostalRecord(
                    villageName = "Indore Nagar",
                    deliveryPostOffice = "Rajwada SO",
                    accountOffice = "Indore HO",
                    district = "SpecialDistrictOnly",
                    pinCode = "452002"
                ),
                PostalRecord(
                    villageName = "Bhopal",
                    deliveryPostOffice = "Bhopal GPO",
                    accountOffice = "Bhopal HO",
                    district = "Bhopal",
                    pinCode = "462001"
                )
            )
        )

        // Exact match first, partial match second
        val indoreResults = repository.search("Indore").results
        assertEquals(2, indoreResults.size)
        assertEquals(MatchTier.EXACT, indoreResults[0].matchTier)
        assertEquals("Indore", indoreResults[0].record.villageName)
        assertEquals(MatchTier.PARTIAL, indoreResults[1].matchTier)

        // Typo "Indroe" fuzzy matches "Indore"
        val fuzzyResults = repository.search("Indroe").results
        assertTrue(fuzzyResults.any { it.record.villageName == "Indore" && it.matchTier == MatchTier.FUZZY })

        // Voice-style query "Indore Post Office" finds "Indore"
        val voiceResults = repository.search("Indore Post Office").results
        assertTrue(voiceResults.any { it.record.villageName == "Indore" })

        // Delivery PO, Account Office, PIN Code, and District must NEVER be searchable
        assertEquals(0, repository.search("UniqueDeliveryPoToken").results.size)
        assertEquals(0, repository.search("UniqueAccountOfficeToken").results.size)
        assertEquals(0, repository.search("452001").results.size)
        assertEquals(0, repository.search("SpecialDistrictOnly").results.size)
    }

    @Test
    fun `merge prevents exact duplicates after normalizing spaces case and pin formatting`() = runBlocking {
        repository.replaceWithRecords(
            listOf(
                PostalRecord(
                    villageName = "Badgaon",
                    deliveryPostOffice = "Indore GPO",
                    accountOffice = "Indore HO",
                    district = "Indore",
                    pinCode = "452001"
                )
            )
        )

        val summary = repository.mergeRecords(
            listOf(
                PostalRecord(
                    villageName = "  badgaon  ",
                    deliveryPostOffice = "INDORE   GPO",
                    accountOffice = "indore ho",
                    district = "Indore",
                    pinCode = "452 001"
                ),
                PostalRecord(
                    villageName = "Mhow",
                    deliveryPostOffice = "Mhow SO",
                    accountOffice = "Indore HO",
                    district = "Indore",
                    pinCode = "453441"
                )
            )
        )

        assertEquals(1, summary.addedCount)
        assertEquals(1, summary.skippedDuplicateCount)
        assertEquals(2, summary.totalInDatabase)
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
        assertEquals("452001", parsed.drafts[0].pinCode)
        assertEquals("Indore", parsed.drafts[0].district)
        assertEquals("452001", PostalNormalizer.normalizePinCode("४५२००१"))
    }
}
