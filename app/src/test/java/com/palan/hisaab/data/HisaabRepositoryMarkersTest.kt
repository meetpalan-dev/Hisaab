package com.palan.hisaab.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Covers the star / pin / archive transaction markers, account pinning, and the cross-account
 * "Singular Transaction" history query. The markers are display-only: they must never move a balance.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HisaabRepositoryMarkersTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: HisaabRepository

    private fun rupees(r: Long): Long = r * 100L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HisaabRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun addTxn(accountId: Long, type: TransactionType, amount: Long, description: String, date: Long?): Long =
        db.transactionDao().insert(
            Transaction(accountId = accountId, type = type, amountMinor = amount, description = description, date = date)
        )

    @Test
    fun markers_neverChangeTheBalance() = runTest {
        val accountId = repository.createAccount("Rudra", rupees(100))
        val id = addTxn(accountId, TransactionType.RECEIVED, rupees(50), "Salary part", 1_000L)
        val account = db.accountDao().getById(accountId)!!
        val before = repository.observeAccountSummary(account).first().balance

        repository.setStarred(id, true)
        repository.setPinned(id, true)
        repository.setArchived(id, true)

        val after = repository.observeAccountSummary(account).first().balance
        assertEquals(before, after)
        val stored = db.transactionDao().getById(id)!!
        assertTrue(stored.starred && stored.pinned && stored.archived)
    }

    @Test
    fun staleCopy_cannotUndoMarkers_onEditOrSettle() = runTest {
        val accountId = repository.createAccount("Rudra", 0L)
        val id = addTxn(accountId, TransactionType.RECEIVED, rupees(80), "Advance", 1_000L)
        val stale = db.transactionDao().getById(id)!! // copy taken before the marker is set

        repository.setStarred(id, true)
        repository.updateTransaction(stale.copy(description = "Advance (edited)"))
        assertTrue(db.transactionDao().getById(id)!!.starred)

        // Swipe-settle then Undo, both with the pre-swipe copy (exactly what the UI passes).
        repository.setSettled(stale, true)
        assertTrue(db.transactionDao().getById(id)!!.settled)
        repository.setSettled(stale, false)
        val restored = db.transactionDao().getById(id)!!
        assertFalse("Undo must actually restore the transaction", restored.settled)
        assertTrue("Settle/undo must not drop the star", restored.starred)
    }

    @Test
    fun accountPinning_survivesEditingTheAccount() = runTest {
        val id = repository.createAccount("Manish", 0L)
        repository.setAccountsPinned(listOf(id), true)
        assertTrue(db.accountDao().getById(id)!!.pinned)

        // The account screen passes a stub Account(id, name) here.
        repository.updateAccountDetails(com.palan.hisaab.data.entity.Account(id = id, name = "Manish"), "Manish K", "99999")
        val account = db.accountDao().getById(id)!!
        assertEquals("Manish K", account.name)
        assertTrue(account.pinned)

        repository.setAccountsPinned(listOf(id), false)
        assertFalse(db.accountDao().getById(id)!!.pinned)
    }

    @Test
    fun singularHistory_isNewestFirst_excludesSplitsAndArchived() = runTest {
        val a = repository.createAccount("A", rupees(10)) // opening balance must not show up
        val b = repository.createAccount("B", 0L)
        val old = addTxn(a, TransactionType.SPENT, rupees(1), "old", 1_000L)
        val newest = addTxn(b, TransactionType.RECEIVED, rupees(2), "newest", 3_000L)
        val mid = addTxn(a, TransactionType.SPENT, rupees(3), "mid", 2_000L)
        val undated = addTxn(b, TransactionType.SPENT, rupees(4), "undated", null)
        val archived = addTxn(a, TransactionType.SPENT, rupees(5), "archived", 4_000L)
        repository.setArchived(archived, true)

        repository.applySplit(
            description = "Dinner",
            shares = listOf(
                SplitShare(name = "Me", amountMinor = rupees(50), isSelf = true),
                SplitShare(name = "C", amountMinor = rupees(50))
            ),
            payerName = "Me",
            date = 5_000L
        )

        val ids = repository.observeSingularTransactions("").first().map { it.transaction.id }
        assertEquals(listOf(newest, mid, old, undated), ids)

        // Search matches description or account name.
        assertEquals(listOf(newest, undated), repository.observeSingularTransactions("B").first().map { it.transaction.id })
        assertEquals(listOf(mid), repository.observeSingularTransactions("mid").first().map { it.transaction.id })
    }

    @Test
    fun backupRoundTrip_keepsMarkersAndAccountPin() = runTest {
        val accountId = repository.createAccount("Rudra", 0L)
        repository.setAccountsPinned(listOf(accountId), true)
        val id = addTxn(accountId, TransactionType.SPENT, rupees(20), "Tea", 1_000L)
        repository.setStarred(id, true)
        repository.setPinned(id, true)
        repository.setArchived(id, true)
        val json = repository.exportAllToJson()

        val db2 = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo2 = HisaabRepository(db2)
            repo2.restoreFromBackupJson(json)
            val restoredAccount = db2.accountDao().getAllOnce().single { it.name == "Rudra" }
            assertTrue(restoredAccount.pinned)
            val restored = db2.transactionDao().getForAccountOnce(restoredAccount.id).single { it.description == "Tea" }
            assertTrue(restored.starred && restored.pinned && restored.archived)
        } finally {
            db2.close()
        }
    }

    @Test
    fun sharingSeveralAccounts_exportsOnlyThoseAndRoundTrips() = runTest {
        val a = repository.createAccount("Alpha", 0L)
        val b = repository.createAccount("Beta", 0L)
        val c = repository.createAccount("Gamma", 0L)
        addTxn(a, TransactionType.SPENT, rupees(10), "a-tea", 1_000L)
        addTxn(b, TransactionType.RECEIVED, rupees(20), "b-pay", 2_000L)
        addTxn(c, TransactionType.SPENT, rupees(30), "c-fuel", 3_000L)

        val json = repository.exportAccountsToJson(setOf(a, c))
        val db2 = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            HisaabRepository(db2).restoreFromBackupJson(json)
            assertEquals(setOf("Alpha", "Gamma"), db2.accountDao().getAllOnce().map { it.name }.toSet() - "Me")
        } finally {
            db2.close()
        }

        val text = repository.buildAccountsText(setOf(a, b))
        assertTrue(text.contains("Alpha") && text.contains("a-tea") && text.contains("Beta") && text.contains("b-pay"))
        assertFalse(text.contains("c-fuel"))
    }

    @Test
    fun pendingBalances_listsOnlyRealAccountsWithABalance_biggestFirst() = runTest {
        val small = repository.createAccount("Small", 0L)
        val big = repository.createAccount("Big", 0L)
        repository.createAccount("Settled", 0L)
        addTxn(small, TransactionType.RECEIVED, rupees(100), "x", 1_000L)
        addTxn(big, TransactionType.SPENT, rupees(900), "y", 2_000L)

        val pending = repository.getPendingBalances()
        assertEquals(listOf("Big", "Small"), pending.map { it.first.name })
        assertEquals(-rupees(900), pending.first().second)
    }
}
