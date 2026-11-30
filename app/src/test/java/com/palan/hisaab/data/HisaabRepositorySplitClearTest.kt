package com.palan.hisaab.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.split.StatusTone
import com.palan.hisaab.ui.split.splitRoleStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A Me-paid split clears once nobody else owes anything (without losing Me's own share from the balance), and Delete Split removes everything it posted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HisaabRepositorySplitClearTest {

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

    private suspend fun meAccountId() = db.accountDao().getAllOnce().first { it.name.equals("Me", ignoreCase = true) }.id

    private suspend fun meSplit(): Long {
        repository.applySplit(
            description = "Dinner",
            shares = listOf(
                SplitShare(name = "Me", amountMinor = rupees(100), isSelf = true),
                SplitShare(name = "C", amountMinor = rupees(100))
            ),
            payerName = "Me",
            date = 1_000L
        )
        return db.splitDao().getAllOnce().single().record.id
    }

    @Test
    fun mePaid_clearsWhenOthersSettled_butKeepsOwnShareInBalance() = runTest {
        meSplit()
        val meId = meAccountId()
        val meTxn = db.transactionDao().getForAccountOnce(meId).single()
        val cAccount = db.accountDao().getAllOnce().first { it.name == "C" }

        // Before anyone pays: still outstanding.
        assertEquals(rupees(200), repository.computeSplitTotalOverrides(meId)[meTxn.id])

        val cTxn = db.transactionDao().getForAccountOnce(cAccount.id).single()
        repository.setSettled(cTxn, true)

        // Everyone else is in: nothing outstanding, so the row reads 0 remaining (→ Cleared)…
        assertEquals(0L, repository.computeSplitTotalOverrides(meId)[meTxn.id])
        // …but Me's own share is still a real expense on the Me account.
        val me = db.accountDao().getById(meId)!!
        assertEquals(-rupees(100), repository.observeAccountSummary(me).first().balance)
    }

    @Test
    fun deleteSplit_removesEveryLinkedEntryAndSettlements() = runTest {
        val splitId = meSplit()
        val meId = meAccountId()
        val cAccount = db.accountDao().getAllOnce().first { it.name == "C" }
        repository.setSettled(db.transactionDao().getForAccountOnce(cAccount.id).single(), true) // creates a "Repayment of Dinner"

        repository.deleteSplit(splitId)

        assertNull(db.splitDao().getRecordById(splitId))
        assertTrue(db.transactionDao().getForAccountOnce(meId).isEmpty())
        assertTrue("share and its settlement repayment must both be gone", db.transactionDao().getForAccountOnce(cAccount.id).isEmpty())
        val me = db.accountDao().getById(meId)!!
        assertEquals(0L, repository.observeAccountSummary(me).first().balance)
    }

    @Test
    fun roleStatus_meWhoPaid_vsSomeoneElsePaid() = runTest {
        val splitId = meSplit()
        val paidByMe = repository.computeSplitStatus(db.splitDao().observeById(splitId).first()!!)
        assertTrue(splitRoleStatus(paidByMe).text.contains("0 of 1 settled"))

        repository.applySplit(
            description = "Cab",
            shares = listOf(
                SplitShare(name = "Me", amountMinor = rupees(50), isSelf = true),
                SplitShare(name = "D", amountMinor = rupees(50))
            ),
            payerName = "D",
            date = 2_000L
        )
        val other = db.splitDao().getAllOnce().first { it.record.description == "Cab" }
        val status = splitRoleStatus(repository.computeSplitStatus(other))
        assertEquals("Me: Unpaid", status.text)
        assertEquals(StatusTone.PENDING, status.tone)

        val dAccount = db.accountDao().getAllOnce().first { it.name == "D" }
        repository.setSettled(db.transactionDao().getForAccountOnce(dAccount.id).single { it.type == TransactionType.RECEIVED }, true)
        val paidBack = splitRoleStatus(repository.computeSplitStatus(db.splitDao().getAllOnce().first { it.record.description == "Cab" }))
        assertEquals("Me: Paid back", paidBack.text)
    }

    @Test
    fun someoneElsePaid_myShareIsPayBack_andRepaymentIsASettlementRecord() = runTest {
        repository.applySplit(
            description = "Cab",
            shares = listOf(
                SplitShare(name = "Me", amountMinor = rupees(500), isSelf = true),
                SplitShare(name = "D", amountMinor = rupees(500))
            ),
            payerName = "D",
            date = 2_000L
        )
        val dAccount = db.accountDao().getAllOnce().first { it.name == "D" }
        val share = db.transactionDao().getForAccountOnce(dAccount.id).single()
        // The RECEIVED-typed share is flagged as a pay-back (I owe D; I never received money).
        assertTrue(share.id in repository.observeSplitAccountInfo(dAccount.id).first().payBackIds)

        repository.setSettled(share, true)
        val repayment = db.transactionDao().getForAccountOnce(dAccount.id).single { it.isRepayment }
        val state = com.palan.hisaab.viewmodel.AccountUiState(
            transactions = db.transactionDao().getForAccountOnce(dAccount.id)
        )
        // Both the settled share and its repayment record sit in Cleared; nothing is left in Active.
        assertTrue(state.activeTransactions.isEmpty())
        assertEquals(2, state.clearedTransactions.size)
        assertTrue(state.isCleared(repayment))
    }
}
