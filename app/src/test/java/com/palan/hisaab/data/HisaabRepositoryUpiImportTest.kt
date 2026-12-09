package com.palan.hisaab.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.util.UpiEntry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Google Pay statement import: one "UPI" account, correct types, and never a duplicate however often it's run. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HisaabRepositoryUpiImportTest {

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

    private fun entry(id: String, received: Boolean, name: String, minor: Long, date: Long) =
        UpiEntry("gpay:$id", received, name, minor, date)

    private val first = listOf(
        entry("1", false, "palan rudra", 60_000L, 1_000L),
        entry("2", true, "PALAN MEET NILESHBHAI", 20_000L, 2_000L),
        entry("3", false, "Zepto", 17_300L, 3_000L)
    )

    @Test
    fun importCreatesOneUpiAccountWithTheRightTypes() = runTest {
        val result = repository.importUpiStatement(first)
        assertEquals(3, result.added)
        assertEquals(0, result.duplicates)

        val account = db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }
        val txns = db.transactionDao().getForAccountOnce(account.id).filter { it.type != TransactionType.INITIAL_BALANCE }
        assertEquals(3, txns.size)
        assertEquals(TransactionType.RECEIVED, txns.single { it.externalId == "gpay:2" }.type)
        assertEquals(TransactionType.SPENT, txns.single { it.externalId == "gpay:1" }.type)
        assertEquals(60_000L, txns.single { it.externalId == "gpay:1" }.amountMinor)
    }

    @Test
    fun importingTheSameStatementTwiceAddsNothing() = runTest {
        repository.importUpiStatement(first)
        val again = repository.importUpiStatement(first)
        assertEquals(0, again.added)
        assertEquals(3, again.duplicates)
        assertEquals(1, db.accountDao().getAllOnce().count { it.name == UPI_ACCOUNT_NAME })
        val account = db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }
        assertEquals(3, db.transactionDao().getForAccountOnce(account.id).count { it.externalId != null })
    }

    @Test
    fun anOverlappingStatementAddsOnlyTheNewPayments() = runTest {
        repository.importUpiStatement(first)
        val overlap = first.drop(1) + entry("4", true, "Foram", 11_000L, 4_000L)
        val result = repository.importUpiStatement(overlap)
        assertEquals(1, result.added)
        assertEquals(2, result.duplicates)
        assertEquals(3, repository.countExistingExternalIds(first.map { it.externalId }))
    }

    @Test
    fun editedImportedPaymentsStillCountAsImported() = runTest {
        repository.importUpiStatement(first)
        val account = db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }
        val t = db.transactionDao().getForAccountOnce(account.id).single { it.externalId == "gpay:1" }
        repository.updateTransaction(t.copy(description = "Rent share", amountMinor = 55_000L))
        assertEquals(0, repository.importUpiStatement(first).added) // the user's edit doesn't make it "new" again
    }

    @Test
    fun nothingToImportCreatesNoAccount() = runTest {
        val result = repository.importUpiStatement(emptyList())
        assertNull(result.accountId)
        assertEquals(0, db.accountDao().getAllOnce().count { it.name == UPI_ACCOUNT_NAME })
    }

    @Test
    fun theUpiAccountIsCreatedPinned() = runTest {
        repository.importUpiStatement(first)
        assertEquals(true, db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }.pinned)
    }

    @Test
    fun sharingTheSameAccountAgainRetagsExistingPaymentsWithoutDuplicating() = runTest {
        // Imported before sources existed: only the provider is known.
        repository.importUpiStatement(first.map { it.copy(source = "gpay:") })
        val again = repository.importUpiStatement(first.map { it.copy(source = "gpay:7567740067") })
        assertEquals(0, again.added)
        assertEquals(3, again.duplicates)
        assertEquals(3, again.linked)

        val account = db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }
        val txns = db.transactionDao().getForAccountOnce(account.id)
        assertEquals(setOf("gpay:7567740067"), txns.mapNotNull { it.upiSource }.toSet())
        assertEquals(3, txns.size)

        // A third time changes nothing at all.
        assertEquals(0, repository.importUpiStatement(first.map { it.copy(source = "gpay:7567740067") }).linked)
    }

    @Test
    fun aSecondPhoneNumberSitsNextToTheFirstInTheSameAccount() = runTest {
        repository.importUpiStatement(first.map { it.copy(source = "gpay:7567740067") })
        val other = listOf(entry("10", false, "Chai", 3_000L, 5_000L).copy(source = "gpay:9876543210"))
        val result = repository.importUpiStatement(other)
        assertEquals(1, result.added)
        val account = db.accountDao().getAllOnce().single { it.name == UPI_ACCOUNT_NAME }
        val sources = db.transactionDao().getForAccountOnce(account.id).mapNotNull { it.upiSource }.toSet()
        assertEquals(setOf("gpay:7567740067", "gpay:9876543210"), sources)
    }
}
