package com.palan.hisaab.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.util.parseBillJson
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bill photos: photo-only entries, the AI fill rules (never overwrite the user), and reply parsing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HisaabRepositoryPhotoTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: HisaabRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HisaabRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun photoOnly(): Long {
        val account = repository.createAccount("Shop", 0L)
        return repository.addTransaction(
            Transaction(accountId = account, type = TransactionType.SPENT, amountMinor = 0L, description = "Bill photo", date = null, photoPath = "bill_1.jpg")
        )
    }

    @Test
    fun aiDetails_fillAPhotoOnlyEntry_andFlagItForReview() = runTest {
        val id = photoOnly()
        val applied = repository.applyAiBillDetails(id, TransactionType.SPENT, 45_000L, "Zudio", 1_000L, "Shopping")
        assertTrue(applied)
        val t = repository.getTransaction(id)!!
        assertEquals(45_000L, t.amountMinor)
        assertEquals("Zudio", t.description)
        assertEquals("Shopping", t.category)
        assertTrue(t.needsReview)
        assertEquals("bill_1.jpg", t.photoPath)
    }

    @Test
    fun aiDetails_neverOverwriteWhatTheUserAlreadyEntered() = runTest {
        val id = photoOnly()
        repository.updateTransaction(repository.getTransaction(id)!!.copy(amountMinor = 9_900L, description = "Typed by me"))
        assertFalse(repository.applyAiBillDetails(id, TransactionType.SPENT, 45_000L, "Zudio", null, null))
        val t = repository.getTransaction(id)!!
        assertEquals(9_900L, t.amountMinor)
        assertEquals("Typed by me", t.description)
        assertFalse(t.needsReview)
    }

    @Test
    fun aiDetails_withoutAnAmount_changeNothing() = runTest {
        val id = photoOnly()
        assertFalse(repository.applyAiBillDetails(id, null, null, "Zudio", null, null))
        assertEquals("Bill photo", repository.getTransaction(id)!!.description)
    }

    @Test
    fun parse_readsFencedReplies() {
        val fenced = parseBillJson("```json\n{\"amount\": 450.5, \"merchant\": \"Zudio\", \"date\": \"2026-08-28\", \"category\": \"shopping\", \"direction\": \"spent\"}\n```")!!
        assertEquals(45_050L, fenced.amountMinor)
        assertEquals("Zudio", fenced.description)
        assertEquals("Shopping", fenced.category)
        assertEquals(TransactionType.SPENT, fenced.type)
        assertTrue(fenced.dateMillis != null)
    }

    @Test
    fun parse_dropsMadeUpCategoriesAndNullFields() {
        val d = parseBillJson("""{"amount": "300", "merchant": null, "date": null, "category": "Spaceships", "direction": "received"}""")!!
        assertEquals(30_000L, d.amountMinor)
        assertNull(d.description)
        assertNull(d.dateMillis)
        assertNull(d.category)
        assertEquals(TransactionType.RECEIVED, d.type)
        assertNull(parseBillJson("sorry, I can't read that"))
    }
}
