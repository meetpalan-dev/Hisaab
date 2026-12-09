package com.palan.hisaab.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import kotlinx.coroutines.flow.Flow

/** A transaction plus the name of the account it belongs to, for the cross-account history view. */
data class TransactionWithAccount(
    @Embedded val transaction: Transaction,
    val accountName: String
)

@Dao
interface TransactionDao {

    @Insert
    suspend fun insert(transaction: Transaction): Long

    @Update
    suspend fun update(transaction: Transaction)

    @Delete
    suspend fun delete(transaction: Transaction)

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY date DESC, id DESC")
    fun observeForAccount(accountId: Long): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY date ASC, id ASC")
    suspend fun getForAccountOnce(accountId: Long): List<Transaction>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND type = :type LIMIT 1")
    suspend fun getInitialBalance(accountId: Long, type: TransactionType = TransactionType.INITIAL_BALANCE): Transaction?

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): Transaction?

    /** Cheap trigger-only query: its actual value is never read, only its re-emission — Room re-runs any Flow query whenever a table it touches changes (insert/update/delete), so combining this into another Flow makes that Flow re-evaluate whenever ANY transaction anywhere changes, including on a completely different account. Used to keep split-status/settlement views live. */
    @Query("SELECT COUNT(*) FROM transactions")
    fun observeChangeMarker(): Flow<Int>

    /** Used for INITIAL_BALANCE. For RECEIVED/SPENT, use [observeIncomeExpenseSum] instead (nets loan-allocated repayment amounts). For isLoan=1 RECEIVED/SPENT, use [observeOutstandingLoanSum] instead (nets out allocations). */
    @Query(
        """
        SELECT COALESCE(SUM(amountMinor), 0) FROM transactions
        WHERE accountId = :accountId AND type = :type AND settled = 0
        """
    )
    fun observeSumByType(accountId: Long, type: TransactionType): Flow<Long>

    /**
     * Non-loan RECEIVED/SPENT total (isLoan = 0) — always face value, a historical fact that
     * never shrinks on its own, except: a repayment transaction (isRepayment=1) is a real
     * transaction and always counts in full here — UNLESS some of its amount was allocated to an
     * outstanding isLoan=1 target, in which case that portion is excluded here because it's
     * already reflected by [observeOutstandingLoanSum] netting that loan's own outstanding total
     * down. Without this split, a repayment settling a loan would get counted twice (once here,
     * once via the loan netting), while a repayment settling a plain Received/Spent hisaab (which
     * has no netting of its own) would otherwise vanish from the balance entirely if excluded
     * outright — this is the one calculation every screen (list, balance header, and settlement)
     * reads from, so there's no second, divergent balance logic.
     */
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE WHEN t.isRepayment = 0 THEN t.amountMinor
                 ELSE MAX(0, t.amountMinor - COALESCE(loanAlloc.loanAllocated, 0))
            END
        ), 0)
        FROM transactions t
        LEFT JOIN (
            SELECT ra.repaymentTransactionId AS rid, SUM(ra.allocatedAmountMinor) AS loanAllocated
            FROM repayment_allocations ra
            INNER JOIN transactions tgt ON tgt.id = ra.targetTransactionId
            WHERE tgt.isLoan = 1
            GROUP BY ra.repaymentTransactionId
        ) loanAlloc ON loanAlloc.rid = t.id
        WHERE t.accountId = :accountId AND t.type = :type AND t.isLoan = 0
        """
    )
    fun observeIncomeExpenseSum(accountId: Long, type: TransactionType): Flow<Long>

    /**
     * Outstanding total for this account's isLoan=1 transactions of [type] — a SPENT+isLoan
     * transaction is the old "Loan Given" (a receivable), a RECEIVED+isLoan one is the old "Loan
     * Taken" (a liability); see [com.palan.hisaab.data.entity.Transaction.isLoan] for the sign
     * rules HisaabRepository.observeAccountSummary applies to these. Each matching transaction
     * contributes its amount minus whatever repayment allocations have already covered it,
     * floored at 0, and 0 outright once manually marked settled.
     */
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE WHEN t.settled = 1 THEN 0
                 ELSE MAX(0, t.amountMinor - COALESCE(alloc.allocated, 0))
            END
        ), 0)
        FROM transactions t
        LEFT JOIN (
            SELECT targetTransactionId, SUM(allocatedAmountMinor) AS allocated
            FROM repayment_allocations
            GROUP BY targetTransactionId
        ) alloc ON alloc.targetTransactionId = t.id
        WHERE t.accountId = :accountId AND t.type = :type AND t.isLoan = 1
        """
    )
    fun observeOutstandingLoanSum(accountId: Long, type: TransactionType): Flow<Long>

    @Query(
        """
        SELECT t.* FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE t.description LIKE '%' || :query || '%'
           OR t.category LIKE '%' || :query || '%'
           OR a.name LIKE '%' || :query || '%'
        ORDER BY t.date DESC
        """
    )
    fun search(query: String): Flow<List<Transaction>>

    /** Re-labels an already-imported payment with the app/number its statement came from; returns how many rows changed (0 if already correct). */
    @Query("UPDATE transactions SET upiSource = :source WHERE externalId = :externalId AND (upiSource IS NULL OR upiSource != :source)")
    suspend fun setUpiSource(externalId: String, source: String): Int

    /** Which of [ids] already exist as imported transactions (callers pass modest chunks to stay under SQLite's variable limit). */
    @Query("SELECT externalId FROM transactions WHERE externalId IN (:ids)")
    suspend fun findExternalIds(ids: List<String>): List<String>

    /** Every attached photo file name, so unreferenced files in the bills folder can be cleaned up. */
    @Query("SELECT photoPath FROM transactions WHERE photoPath IS NOT NULL")
    suspend fun getAllPhotoPaths(): List<String>

    // Single-column flag updates, so a toggle can never overwrite other fields with a stale copy of the row.
    @Query("UPDATE transactions SET starred = :value WHERE id = :id")
    suspend fun setStarred(id: Long, value: Boolean)

    @Query("UPDATE transactions SET pinned = :value WHERE id = :id")
    suspend fun setPinned(id: Long, value: Boolean)

    @Query("UPDATE transactions SET archived = :value WHERE id = :id")
    suspend fun setArchived(id: Long, value: Boolean)

    /**
     * Every "singular" transaction across all accounts — i.e. not part of any Split (neither the
     * payer's combined total nor a participant's share) — newest first, undated ones last, ties
     * broken by id (newest insert first). Opening balances and archived transactions are left out.
     * A blank [query] matches everything; otherwise it matches description, category or account name.
     */
    @Query(
        """
        SELECT t.*, a.name AS accountName FROM transactions t
        INNER JOIN accounts a ON a.id = t.accountId
        WHERE t.type != 'INITIAL_BALANCE'
          AND t.archived = 0
          AND t.id NOT IN (SELECT meTransactionId FROM split_records WHERE meTransactionId IS NOT NULL)
          AND t.id NOT IN (SELECT transactionId FROM split_participants WHERE transactionId IS NOT NULL)
          AND (:query = '' OR t.description LIKE '%' || :query || '%'
               OR t.category LIKE '%' || :query || '%'
               OR a.name LIKE '%' || :query || '%')
        ORDER BY (t.date IS NULL) ASC, t.date DESC, t.id DESC
        """
    )
    fun observeSingularWithAccount(query: String): Flow<List<TransactionWithAccount>>

    @Query("DELETE FROM transactions WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)
}
