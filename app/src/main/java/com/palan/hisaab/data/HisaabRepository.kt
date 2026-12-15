package com.palan.hisaab.data

import androidx.room.withTransaction
import com.palan.hisaab.data.dao.OutstandingHisaab
import com.palan.hisaab.data.dao.TargetAllocatedSum
import com.palan.hisaab.data.entity.Account
import com.palan.hisaab.data.entity.RepaymentAllocation
import com.palan.hisaab.data.entity.SplitParticipantRecord
import com.palan.hisaab.data.entity.SplitRecord
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class AccountSummary(
    val account: Account,
    val initialBalance: Long,
    val received: Long,
    val spent: Long,
    val loanGiven: Long = 0,
    val loanTaken: Long = 0
) {
    val balance: Long get() = initialBalance + received - spent + loanGiven - loanTaken
    val hasLoans: Boolean get() = loanGiven != 0L || loanTaken != 0L
}

/** One allocation applied while settling a hisaab: "cover ₹X of this outstanding transaction." Computed automatically by [HisaabRepository.settleHisaab] — no longer something the user picks by hand. */
data class RepaymentAllocationInput(val targetTransactionId: Long, val amountMinor: Long)

/** What a confirmed "Settle Hisaab" settlement applied, for the confirmation summary. */
data class RepaymentResult(
    val repaymentTransactionId: Long,
    val repaymentAmountMinor: Long,
    val totalAllocatedMinor: Long,
    val cleared: List<Transaction>,
    val partiallyPaid: List<Pair<Transaction, Long>> // transaction to remaining-after
) {
    /** Any amount left over once every eligible outstanding hisaab was already fully covered — never force-assigned, just part of the recorded transaction's own amount. */
    val unallocatedMinor: Long get() = (repaymentAmountMinor - totalAllocatedMinor).coerceAtLeast(0L)
}

class HisaabRepository(private val db: AppDatabase) {

    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val repaymentAllocationDao = db.repaymentAllocationDao()
    private val splitDao = db.splitDao()

    fun observeAccounts(): Flow<List<Account>> = accountDao.observeAll()

    fun searchAccounts(query: String): Flow<List<Account>> = accountDao.searchByName(query)

    fun searchTransactions(query: String): Flow<List<Transaction>> = transactionDao.search(query)

    /** Combines the type sums into one summary for a single account (used on Home). Received/Spent exclude repayment transactions; Loan Given (SPENT+isLoan) and Loan Taken (RECEIVED+isLoan) are net of any repayment allocations, so a repayment's balance effect flows entirely through the loan side — never double-counted. Spent is further reduced by [observeSplitRecoveredTotal] for any Split-linked "Me" total this account holds, since that recovery happens as a real transaction on a *different* account and would otherwise never show up here. */
    fun observeAccountSummary(account: Account): Flow<AccountSummary> =
        combine(
            transactionDao.observeSumByType(account.id, TransactionType.INITIAL_BALANCE),
            transactionDao.observeIncomeExpenseSum(account.id, TransactionType.RECEIVED),
            transactionDao.observeIncomeExpenseSum(account.id, TransactionType.SPENT),
            transactionDao.observeOutstandingLoanSum(account.id, TransactionType.SPENT),
            transactionDao.observeOutstandingLoanSum(account.id, TransactionType.RECEIVED)
        ) { initial, received, spent, loanGiven, loanTaken ->
            LoanSums(initial, received, spent, loanGiven, loanTaken)
        }.combine(observeSplitRecoveredTotal(account.id)) { sums, splitRecovered ->
            AccountSummary(account, sums.initial, sums.received, sums.spent - splitRecovered, sums.loanGiven, sums.loanTaken)
        }

    fun observeTransactions(accountId: Long): Flow<List<Transaction>> =
        transactionDao.observeForAccount(accountId)

    /** How much of each loan transaction in this account has been covered by repayment allocations so far, keyed by transaction id. Used to show "Repaid ₹X / Remaining ₹Y" on partially-paid rows. */
    fun observeAllocatedSums(accountId: Long): Flow<Map<Long, Long>> =
        repaymentAllocationDao.observeAllocatedSumsForAccount(accountId).map { rows: List<TargetAllocatedSum> ->
            rows.associate { it.targetTransactionId to it.allocatedMinor }
        }

    /** Live summary for one account looked up by id (for the Account/Hisab page). Applies the same Split-recovery adjustment to Spent as [observeAccountSummary], so the two screens can never disagree. */
    fun observeAccountSummaryById(accountId: Long): Flow<AccountSummary> =
        accountDao.observeById(accountId).combine(
            combine(
                transactionDao.observeSumByType(accountId, TransactionType.INITIAL_BALANCE),
                transactionDao.observeIncomeExpenseSum(accountId, TransactionType.RECEIVED),
                transactionDao.observeIncomeExpenseSum(accountId, TransactionType.SPENT),
                transactionDao.observeOutstandingLoanSum(accountId, TransactionType.SPENT),
                transactionDao.observeOutstandingLoanSum(accountId, TransactionType.RECEIVED)
            ) { initial, received, spent, loanGiven, loanTaken ->
                LoanSums(initial, received, spent, loanGiven, loanTaken)
            }.combine(observeSplitRecoveredTotal(accountId)) { sums, splitRecovered ->
                sums.copy(spent = sums.spent - splitRecovered)
            }
        ) { account, sums ->
            AccountSummary(
                account = account ?: Account(id = accountId, name = ""),
                initialBalance = sums.initial,
                received = sums.received,
                spent = sums.spent,
                loanGiven = sums.loanGiven,
                loanTaken = sums.loanTaken
            )
        }

    private data class LoanSums(
        val initial: Long,
        val received: Long,
        val spent: Long,
        val loanGiven: Long,
        val loanTaken: Long
    )

    suspend fun createAccount(name: String, startingBalanceMinor: Long, phoneNumber: String? = null, photoPath: String? = null): Long {
        val id = accountDao.insert(Account(name = name.trim(), phoneNumber = phoneNumber?.trim()?.ifBlank { null }, photoPath = photoPath))
        if (startingBalanceMinor != 0L) {
            transactionDao.insert(
                Transaction(
                    accountId = id,
                    type = TransactionType.INITIAL_BALANCE,
                    amountMinor = startingBalanceMinor,
                    description = "Initial Balance",
                    date = System.currentTimeMillis()
                )
            )
        }
        return id
    }

    suspend fun getInitialBalanceTransaction(accountId: Long): Transaction? =
        transactionDao.getInitialBalance(accountId)

    /** Sets or updates the single Initial Balance transaction for an account. */
    suspend fun setInitialBalance(accountId: Long, amountMinor: Long, date: Long) {
        val existing = transactionDao.getInitialBalance(accountId)
        if (existing != null) {
            transactionDao.update(
                existing.copy(amountMinor = amountMinor, date = date, updatedAt = System.currentTimeMillis())
            )
        } else {
            transactionDao.insert(
                Transaction(
                    accountId = accountId,
                    type = TransactionType.INITIAL_BALANCE,
                    amountMinor = amountMinor,
                    description = "Initial Balance",
                    date = date
                )
            )
        }
    }

    /** Inserts the transaction and returns its new id. */
    suspend fun addTransaction(transaction: Transaction): Long = transactionDao.insert(transaction)

    suspend fun getTransaction(id: Long): Transaction? = transactionDao.getById(id)

    /** How many of these imported-transaction ids are already in the app. */
    suspend fun countExistingExternalIds(ids: Collection<String>): Int =
        ids.distinct().chunked(400).sumOf { transactionDao.findExternalIds(it).size }

    /**
     * Imports Google Pay statement entries into the "UPI" account (created on first use). Each
     * payment carries its UPI transaction id, so entries already in the app are skipped — importing
     * the same statement twice, or overlapping statements, never duplicates anything. All-or-nothing.
     */
    suspend fun importUpiStatement(entries: List<com.palan.hisaab.util.UpiEntry>): UpiImportResult = db.withTransaction {
        if (entries.isEmpty()) return@withTransaction UpiImportResult(accountId = null, added = 0, duplicates = 0)
        val existing = entries.map { it.externalId }.distinct().chunked(400).flatMap { transactionDao.findExternalIds(it) }.toSet()
        // Payments already here are left exactly as they are (any edits stay) — only their source label
        // is refreshed, so sharing the same Google Pay account's statement again keeps one tidy source.
        var linked = 0
        for (e in entries) {
            if (e.externalId in existing && e.source.isNotBlank()) linked += transactionDao.setUpiSource(e.externalId, e.source)
        }
        val fresh = entries.filter { it.externalId !in existing }
        val duplicates = entries.size - fresh.size
        if (fresh.isEmpty()) return@withTransaction UpiImportResult(accountDao.findByExactName(UPI_ACCOUNT_NAME)?.id, 0, duplicates, linked)
        // The UPI account is created pinned, so it sits at the top of Home from the start.
        val accountId = accountDao.findByExactName(UPI_ACCOUNT_NAME)?.id ?: accountDao.insert(Account(name = UPI_ACCOUNT_NAME, pinned = true))
        for (e in fresh) {
            transactionDao.insert(
                Transaction(
                    accountId = accountId,
                    type = if (e.received) TransactionType.RECEIVED else TransactionType.SPENT,
                    amountMinor = e.amountMinor,
                    description = e.counterparty,
                    date = e.dateMillis,
                    externalId = e.externalId,
                    upiSource = e.source.ifBlank { null }
                )
            )
        }
        UpiImportResult(accountId, fresh.size, duplicates, linked)
    }

    suspend fun getAllPhotoPaths(): List<String> = transactionDao.getAllPhotoPaths()

    /**
     * Fills in a photo-only (amount 0) transaction from what the AI bill reader found, and marks it
     * "needs review". Does nothing if the transaction is gone or the user has already entered an
     * amount themselves — the reader never overwrites the user's own input.
     */
    suspend fun applyAiBillDetails(
        id: Long,
        type: TransactionType?,
        amountMinor: Long?,
        description: String?,
        date: Long?,
        category: String?
    ): Boolean {
        val current = transactionDao.getById(id) ?: return false
        if (current.amountMinor != 0L || current.photoPath == null) return false
        if (amountMinor == null || amountMinor <= 0L) return false
        transactionDao.update(
            current.copy(
                type = type ?: current.type,
                amountMinor = amountMinor,
                description = description?.takeIf { it.isNotBlank() } ?: current.description,
                date = date ?: current.date,
                category = category ?: current.category,
                needsReview = true,
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun updateTransaction(transaction: Transaction) {
        // The starred/pinned/archived markers are owned by their own setters; keep whatever is
        // stored so an edit made from an older copy of the row can't silently undo them.
        val stored = transactionDao.getById(transaction.id)
        transactionDao.update(
            transaction.copy(
                starred = stored?.starred ?: transaction.starred,
                pinned = stored?.pinned ?: transaction.pinned,
                archived = stored?.archived ?: transaction.archived,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** Deletes a transaction. If it was a repayment, its allocations cascade-delete with it (DB foreign key), so we recompute settled/remaining on whatever loans it had covered — otherwise a fully-cleared loan could be left silently marked "Paid" for a repayment that no longer exists. If it was itself a loan transaction, its allocations cascade-delete too (harmless, the loan is gone). */
    suspend fun deleteTransaction(transaction: Transaction) {
        db.withTransaction {
            val affectedTargets = if (transaction.isRepayment) {
                repaymentAllocationDao.getForRepayment(transaction.id).map { it.targetTransactionId }
            } else emptyList()
            transactionDao.delete(transaction)
            affectedTargets.forEach { targetId ->
                val target = transactionDao.getById(targetId) ?: return@forEach
                val remaining = target.amountMinor - repaymentAllocationDao.sumForTarget(targetId)
                if (target.settled && remaining > 0) {
                    transactionDao.update(target.copy(settled = false, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    /**
     * Marks any transaction Settled/Cleared or restores it to Active by hand — this is
     * the "quick manual settlement" swipe action, and also the button behind it on the
     * Edit Transaction screen. Never deletes it — it stays visible in history and in
     * the All tab either way, it just moves between the Active and Cleared tabs, and
     * (for a loan) drops out of the outstanding-loan totals once settled.
     */
    suspend fun toggleSettled(transaction: Transaction) {
        val current = transactionDao.getById(transaction.id) ?: return
        setSettled(current, !current.settled)
    }

    /**
     * Sets a transaction's Active/Cleared status explicitly — used by the swipe gesture and its
     * Undo, the Edit Transaction "Mark as Settled" button, and Split Details. A no-op if it's
     * already in the requested state.
     *
     * Marking a transaction Settled is no longer just a status flag — it generates the real
     * opposite-direction transaction for whatever's still outstanding, tagged "Repayment of X"
     * and linked via a full allocation, exactly as if Settle Hisaab had been used for that exact
     * amount. That's what actually moves the account's balance; a boolean alone never should
     * (marking something Cleared without that money genuinely having moved would be lying about
     * the balance). Restoring undoes it: the synthesized repayment (and its allocation) is
     * removed so the amount becomes owed again — unless that repayment also helped cover some
     * other transaction (e.g. it was later swept up by a broader Settle Hisaab), in which case
     * only this allocation is removed and the repayment itself is left alone.
     */
    suspend fun setSettled(stale: Transaction, settled: Boolean): Unit = db.withTransaction {
        // Always work from the stored row, not the caller's copy: the swipe gesture's Undo passes
        // the row as it was *before* the swipe, so comparing against that copy made Undo a no-op,
        // and writing it back would also overwrite any star/pin/archive changed in the meantime.
        val transaction = transactionDao.getById(stale.id) ?: return@withTransaction
        if (transaction.settled == settled) return@withTransaction
        if (settled) {
            val remaining = remainingOf(transaction)
            if (remaining > 0L && !transaction.isRepayment && transaction.type != TransactionType.INITIAL_BALANCE) {
                val repaymentType = if (transaction.type == TransactionType.RECEIVED) TransactionType.SPENT else TransactionType.RECEIVED
                val repaymentId = transactionDao.insert(
                    Transaction(
                        accountId = transaction.accountId,
                        type = repaymentType,
                        amountMinor = remaining,
                        description = "Repayment of ${transaction.description}",
                        date = System.currentTimeMillis(),
                        isRepayment = true
                    )
                )
                repaymentAllocationDao.insert(
                    RepaymentAllocation(repaymentTransactionId = repaymentId, targetTransactionId = transaction.id, allocatedAmountMinor = remaining)
                )
            }
            transactionDao.update(transaction.copy(settled = true, updatedAt = System.currentTimeMillis()))
        } else {
            for (alloc in repaymentAllocationDao.getForTarget(transaction.id)) {
                repaymentAllocationDao.delete(alloc)
                val repayment = transactionDao.getById(alloc.repaymentTransactionId) ?: continue
                val stillUsed = repaymentAllocationDao.getForRepayment(repayment.id).isNotEmpty()
                if (!stillUsed) transactionDao.delete(repayment)
            }
            transactionDao.update(transaction.copy(settled = false, updatedAt = System.currentTimeMillis()))
        }
    }

    /**
     * Which outstanding transaction type a repayment of [repaymentType] is eligible to cover,
     * based on direction — a SPENT repayment (you're paying money out) settles outstanding
     * RECEIVED transactions (money that came in and is still owed back, whether or not it's
     * flagged as a loan); a RECEIVED repayment (money is coming back to you) settles outstanding
     * SPENT transactions (money that went out and is still owed to you). The isLoan flag only
     * changes how a transaction counts toward the account's balance — it never changes who's
     * eligible to settle it.
     */
    private fun eligibleTargetTypes(repaymentType: TransactionType): List<TransactionType> =
        if (repaymentType == TransactionType.SPENT) listOf(TransactionType.RECEIVED) else listOf(TransactionType.SPENT)

    suspend fun getOutstandingHisaabs(accountId: Long, repaymentType: TransactionType): List<OutstandingHisaab> =
        repaymentAllocationDao.getOutstanding(accountId, eligibleTargetTypes(repaymentType))

    /**
     * "Settle Hisaab": records a real Received/Spent transaction for the actual amount paid or
     * received, then automatically applies it against this account's outstanding hisaab — the
     * user never has to pick which historical transaction it belongs to. Outstanding transactions
     * are covered oldest-first: each one is covered in full (and marked Cleared) until the amount
     * runs out, the one it runs out on becomes Partially Settled with its own remaining balance
     * tracked, and anything after that stays untouched. If the amount paid is more than the total
     * outstanding, the extra is simply left as part of the recorded transaction — never force-fit
     * against an already-settled hisaab. The whole thing (transaction + every allocation + every
     * status flip) is one all-or-nothing operation.
     */
    suspend fun settleHisaab(
        accountId: Long,
        type: TransactionType,
        amountMinor: Long,
        description: String,
        date: Long?
    ): RepaymentResult = db.withTransaction {
        val outstanding = repaymentAllocationDao.getOutstanding(accountId, eligibleTargetTypes(type))
        var pool = amountMinor
        val allocations = mutableListOf<RepaymentAllocationInput>()
        for (hisaab in outstanding) {
            if (pool <= 0L) break
            val take = minOf(pool, hisaab.remainingMinor)
            if (take > 0L) {
                allocations.add(RepaymentAllocationInput(hisaab.transaction.id, take))
                pool -= take
            }
        }
        applyRepayment(accountId, type, amountMinor, description, date, allocations)
    }

    /**
     * Records a repayment: inserts the RECEIVED/SPENT transaction (flagged isRepayment) plus one
     * RepaymentAllocation per hisaab [allocations] covers, and marks each fully-covered target
     * settled — used internally by [settleHisaab]'s automatic allocation. All-or-nothing — if
     * anything fails, nothing is written, so a partial settlement can never leave the ledger with
     * an allocation but no transaction (or vice versa).
     */
    private suspend fun applyRepayment(
        accountId: Long,
        type: TransactionType,
        amountMinor: Long,
        description: String,
        date: Long?,
        allocations: List<RepaymentAllocationInput>
    ): RepaymentResult = db.withTransaction {
        val repaymentId = transactionDao.insert(
            Transaction(
                accountId = accountId,
                type = type,
                amountMinor = amountMinor,
                description = description,
                date = date,
                isRepayment = true
            )
        )
        val cleared = mutableListOf<Transaction>()
        val partial = mutableListOf<Pair<Transaction, Long>>()
        var totalAllocated = 0L
        for (alloc in allocations) {
            if (alloc.amountMinor <= 0L) continue
            repaymentAllocationDao.insert(
                RepaymentAllocation(
                    repaymentTransactionId = repaymentId,
                    targetTransactionId = alloc.targetTransactionId,
                    allocatedAmountMinor = alloc.amountMinor
                )
            )
            totalAllocated += alloc.amountMinor
            val target = transactionDao.getById(alloc.targetTransactionId) ?: continue
            val allocatedForTarget = repaymentAllocationDao.sumForTarget(alloc.targetTransactionId)
            val remaining = target.amountMinor - allocatedForTarget
            if (remaining <= 0L) {
                transactionDao.update(target.copy(settled = true, updatedAt = System.currentTimeMillis()))
                cleared.add(target)
            } else {
                partial.add(target to remaining)
            }
        }
        RepaymentResult(
            repaymentTransactionId = repaymentId,
            repaymentAmountMinor = amountMinor,
            totalAllocatedMinor = totalAllocated,
            cleared = cleared,
            partiallyPaid = partial
        )
    }

    suspend fun deleteAccount(account: Account) {
        accountDao.delete(account) // CASCADE removes its transactions
    }

    /** Deletes several accounts at once — the protected "Me" account is skipped even if it's somehow included, as a second line of defense beyond the UI already excluding it from selection. All-or-nothing: either every eligible account (and its transactions, via cascade) is removed, or none are. */
    suspend fun deleteAccounts(accountIds: List<Long>) = db.withTransaction {
        for (id in accountIds) {
            val account = accountDao.getById(id) ?: continue
            if (account.name.equals("Me", ignoreCase = true)) continue
            accountDao.delete(account)
        }
    }

    // Both of these re-read the stored row first: callers often pass a stub Account(id, name), and
    // writing that straight back would silently reset fields it doesn't carry (pinned, createdAt).
    suspend fun renameAccount(account: Account, newName: String) {
        val current = accountDao.getById(account.id) ?: account
        accountDao.update(current.copy(name = newName.trim()))
    }

    suspend fun updateAccountDetails(account: Account, newName: String, phoneNumber: String?) {
        val current = accountDao.getById(account.id) ?: account
        accountDao.update(current.copy(name = newName.trim(), phoneNumber = phoneNumber?.trim()?.ifBlank { null }))
    }

    suspend fun setAccountPhoto(accountId: Long, photoPath: String?) = accountDao.setPhoto(accountId, photoPath)

    suspend fun getAllAccountPhotoPaths(): List<String> = accountDao.getAllPhotoPaths()

    /** Several chosen accounts as one importable JSON — same format as the full backup, scoped to [accountIds]. */
    suspend fun exportAccountsToJson(accountIds: Set<Long>): String =
        buildBackupJson(accountIds = accountIds, onlyTransactionIds = null)

    /**
     * A readable summary of several accounts for sharing as plain text: per account its balance,
     * Received/Spent totals and every transaction, newest first. Accounts that are payment
     * histories (UPI) list their payments without a balance.
     */
    suspend fun buildAccountsText(accountIds: Set<Long>): String {
        val sb = StringBuilder()
        val fmt = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
        accountDao.getAllOnce().filter { it.id in accountIds }.forEach { account ->
            val txns = transactionDao.getForAccountOnce(account.id)
                .filter { it.type != TransactionType.INITIAL_BALANCE }
                .sortedWith(compareByDescending<Transaction> { it.date ?: 0L }.thenByDescending { it.id })
            val isUpi = account.name.equals(UPI_ACCOUNT_NAME, ignoreCase = true)
            sb.appendLine(account.name)
            if (!isUpi) sb.appendLine("Balance: ${com.palan.hisaab.util.Money.format(observeAccountSummary(account).first().balance)}")
            sb.appendLine()
            txns.forEach { t ->
                val date = t.date?.let { fmt.format(java.util.Date(it)) } ?: "No date"
                sb.appendLine("$date - ${t.description} - ${com.palan.hisaab.util.Money.formatSigned(t.amountMinor, t.type, t.isLoan)}")
            }
            sb.appendLine()
            sb.appendLine("----------")
            sb.appendLine()
        }
        return sb.toString().trimEnd()
    }

    /**
     * Accounts with something pending, meaning a non-zero balance, biggest first. "Me" and the UPI
     * payment history are left out. Direction isn't judged here; the caller just reports amounts.
     */
    suspend fun getPendingBalances(): List<Pair<Account, Long>> =
        accountDao.getAllOnce()
            .filter { !it.name.equals("Me", ignoreCase = true) && !it.name.equals(UPI_ACCOUNT_NAME, ignoreCase = true) }
            .map { it to observeAccountSummary(it).first().balance }
            .filter { it.second != 0L }
            .sortedByDescending { kotlin.math.abs(it.second) }

    /** Pins or unpins several accounts at once (Home selection mode). */
    suspend fun setAccountsPinned(accountIds: Collection<Long>, pinned: Boolean) {
        if (accountIds.isEmpty()) return
        accountDao.setPinned(accountIds.toList(), pinned)
    }

    // -- Transaction markers: display-only flags, they never touch balances or allocations. --
    suspend fun setStarred(transactionId: Long, starred: Boolean) = transactionDao.setStarred(transactionId, starred)
    suspend fun setPinned(transactionId: Long, pinned: Boolean) = transactionDao.setPinned(transactionId, pinned)
    suspend fun setArchived(transactionId: Long, archived: Boolean) = transactionDao.setArchived(transactionId, archived)

    /** All non-split transactions across every account, newest first — the Home "Singular Transaction" history. See [TransactionDao.observeSingularWithAccount]. */
    fun observeSingularTransactions(query: String): Flow<List<com.palan.hisaab.data.dao.TransactionWithAccount>> =
        transactionDao.observeSingularWithAccount(query.trim())

    suspend fun getAllAccountsOnce(): List<Account> = accountDao.getAllOnce()

    /**
     * Applies a split expense, based on who actually paid the bill ([payerName], matched against
     * [shares] by name):
     *  - If I'm the payer, ONE Spent transaction is posted on the persistent "Me" account for the
     *    FULL amount I fronted — not just my own share — so my own tab tracks "how much am I still
     *    owed back from this," the way a running tab would. Its live remaining amount is
     *    recomputed by [computeSplitTotalOverrides] from how much everyone else has actually
     *    settled on their own account, so it shrinks automatically toward just my own share as
     *    they pay me back — nothing is ever edited on this transaction directly to make that
     *    happen; my own share simply never counts as "recovered."
     *  - Everyone else's share becomes a debt *to the payer*, recorded as a plain Spent/Received
     *    entry (never as Loan Given/Taken — Split deliberately avoids that framing, see
     *    computeSplitStatus). If the payer is Me, each other participant's share posts as Spent on
     *    their account: I spent that amount on their behalf, so it shows as -₹X there, exactly the
     *    transaction that occurred. If I'm one of those people instead (someone else paid), my
     *    share posts as Received on the payer's account: I received that value from them and still
     *    owe it back, later settled by a Spent repayment.
     *  - A participant who is neither the payer nor "Me" owes the payer, not me — this app's
     *    accounts each track a Me-vs-that-person ledger, so there's no honest place to post a
     *    debt between two other people. That share is left unrecorded (flagged in the result and
     *    in Split History) rather than silently invented on some account's balance.
     *
     * The full breakdown — every participant, their share, and whether it was actually recorded
     * to a ledger — is always saved to Split History regardless, so nothing about the split is
     * ever lost even when only part of it could be posted as real transactions.
     */
    suspend fun applySplit(description: String, shares: List<SplitShare>, payerName: String, date: Long): SplitApplyResult = db.withTransaction {
        val postedAccountIds = mutableListOf<Long>()
        val unrecordedParticipants = mutableListOf<String>()
        val participantRecords = mutableListOf<SplitParticipantRecord>()
        val totalMinor = shares.sumOf { it.amountMinor }
        val label = description.ifBlank { "Split" }
        val payerIsSelf = shares.any { it.isSelf && it.name.equals(payerName, ignoreCase = true) }

        // Resolve (and create if needed) the payer's own account up front, since a non-self payer's
        // account may not exist yet and multiple other shares might need to post debts to it.
        var payerAccountId: Long? = null
        if (!payerIsSelf) {
            val payerShare = shares.firstOrNull { it.name.equals(payerName, ignoreCase = true) }
            payerAccountId = payerShare?.existingAccountId ?: accountDao.insert(Account(name = payerName, phoneNumber = payerShare?.phoneNumber?.ifBlank { null }))
        }

        // If I'm the payer, record the FULL amount up front as one combined entry.
        var meTransactionId: Long? = null
        if (payerIsSelf && totalMinor > 0L) {
            val meId = getOrCreateMeAccount()
            meTransactionId = transactionDao.insert(
                Transaction(accountId = meId, type = TransactionType.SPENT, amountMinor = totalMinor, description = label, date = date)
            )
            postedAccountIds.add(meId)
        }

        for (share in shares) {
            val isPayer = share.name.equals(payerName, ignoreCase = true)
            var recorded = false
            var linkedTransactionId: Long? = null

            if (share.amountMinor > 0L) {
                when {
                    isPayer && share.isSelf -> {
                        // Already covered by the combined Me total above.
                        recorded = true
                        linkedTransactionId = meTransactionId
                    }
                    isPayer -> {
                        // Someone else paid the whole bill; nothing to record for their own share.
                    }
                    share.isSelf -> {
                        // I owe the payer my share -- they covered it for me, so from a plain
                        // transaction-direction view I "received" that value and still need to
                        // pay it back (settled later by a Spent repayment). payerAccountId is
                        // always set here since this branch only runs when the payer isn't me.
                        val payTo = payerAccountId!!
                        linkedTransactionId = transactionDao.insert(
                            Transaction(accountId = payTo, type = TransactionType.RECEIVED, amountMinor = share.amountMinor, description = label, date = date)
                        )
                        postedAccountIds.add(payTo)
                        recorded = true
                    }
                    payerIsSelf -> {
                        // I paid, they owe me -- I spent this amount on their behalf, so it's a
                        // plain Spent entry on their account (settled later by a Received repayment).
                        val accountId = share.existingAccountId ?: accountDao.insert(Account(name = share.name, phoneNumber = share.phoneNumber?.ifBlank { null }))
                        linkedTransactionId = transactionDao.insert(
                            Transaction(accountId = accountId, type = TransactionType.SPENT, amountMinor = share.amountMinor, description = label, date = date)
                        )
                        postedAccountIds.add(accountId)
                        recorded = true
                    }
                    else -> {
                        // Neither the payer nor me — a debt between two other people this app can't track.
                        unrecordedParticipants.add(share.name)
                    }
                }
            }

            participantRecords.add(
                SplitParticipantRecord(splitId = 0, name = share.name, amountMinor = share.amountMinor, isPayer = isPayer, recorded = recorded, transactionId = linkedTransactionId)
            )
        }

        val splitId = splitDao.insertRecord(
            SplitRecord(description = label, totalMinor = totalMinor, payerName = payerName, date = date, meTransactionId = meTransactionId)
        )
        splitDao.insertParticipants(participantRecords.map { it.copy(splitId = splitId) })

        SplitApplyResult(postedToAccountIds = postedAccountIds, unrecordedParticipants = unrecordedParticipants)
    }

    fun observeSplitHistory(): Flow<List<com.palan.hisaab.data.dao.SplitRecordWithParticipants>> = splitDao.observeAll()

    /** Live version of [observeSplitHistory] that also computes each participant's recovered/remaining amount and the split's overall status — used by Split History. */
    fun observeSplitHistoryWithStatus(): Flow<List<SplitStatusSummary>> =
        // The change marker re-triggers this whenever any transaction anywhere changes, so recovered/remaining stay live (as in Split Details) while Home's History list stays open.
        splitDao.observeAll().combine(transactionDao.observeChangeMarker()) { list, _ -> list.map { computeSplitStatus(it) } }

    /** How much of a transaction is still outstanding right now: 0 once settled, otherwise its amount minus whatever's been allocated against it so far. Shared by the split-total override and split-status calculations so they can never disagree with each other. */
    private suspend fun remainingOf(transaction: Transaction): Long =
        if (transaction.settled) 0L
        else (transaction.amountMinor - repaymentAllocationDao.sumForTarget(transaction.id)).coerceAtLeast(0L)

    /**
     * If [txn] is a Split's combined "Me" total (see [applySplit]), computes its live remaining
     * amount: my own share stays baked in forever, plus whatever every other participant still
     * hasn't cleared on their own account. Returns null if [txn] isn't one. This is the single
     * shared calculation behind [computeSplitTotalOverrides] (per-row display),
     * [observeSplitRecoveredTotal] (account-level balance adjustment), and [computeSplitStatus]
     * (Split History) — so all three can never drift out of sync with each other.
     */
    private suspend fun splitLinkedRemaining(txn: Transaction): Long? {
        if (txn.type != TransactionType.SPENT) return null
        val record = splitDao.findByMeTransactionId(txn.id) ?: return null
        // Once nobody else owes anything on this split, what's left is just my own share — an
        // expense I already covered myself, not something outstanding. It reads as 0 remaining
        // (so the row moves from Active to Cleared) rather than lingering as an unpaid remainder.
        // The account *balance* is unaffected: see [splitBalanceRemaining], which keeps my share.
        if (hasTrackedOthers(record) && othersRemaining(record) == 0L) return 0L
        return splitBalanceRemaining(txn, record)
    }

    /** True when at least one other participant's share is tracked as a transaction — "everyone has settled" only means something if someone actually owed. */
    private suspend fun hasTrackedOthers(record: com.palan.hisaab.data.dao.SplitRecordWithParticipants): Boolean =
        record.participants.any { p -> !p.isPayer && p.transactionId?.let { transactionDao.getById(it) } != null }

    /** What the other participants still owe on a Me-paid split (0 when everyone has settled, or when nobody's share is tracked). */
    private suspend fun othersRemaining(record: com.palan.hisaab.data.dao.SplitRecordWithParticipants): Long {
        var remaining = 0L
        for (p in record.participants) {
            if (p.isPayer) continue
            val linkedId = p.transactionId ?: continue
            val linked = transactionDao.getById(linkedId) ?: continue
            remaining += remainingOf(linked)
        }
        return remaining
    }

    /**
     * The remaining figure the account *balance* uses: my own share stays baked in forever (it's
     * my personal expense and never "recovered"), plus whatever the others still owe. Kept
     * separate from [splitLinkedRemaining] on purpose — the display treats my share as covered,
     * but the balance must keep counting it, and a manual Mark-as-Settled on the total still
     * zeroes it exactly as before.
     */
    private suspend fun splitBalanceRemaining(
        txn: Transaction,
        record: com.palan.hisaab.data.dao.SplitRecordWithParticipants
    ): Long {
        if (txn.settled) return 0L
        var remaining = othersRemaining(record)
        for (p in record.participants) if (p.isPayer) remaining += p.amountMinor
        return remaining.coerceAtMost(txn.amountMinor)
    }

    /**
     * For every transaction in [accountId] that's a split's combined "Me" total (see
     * [applySplit]), its live remaining amount. This is a read-time view, not a stored balance —
     * each participant's own settlement is still the only place that's actually written to, so it
     * can never drift out of sync with what really happened on their account. Built directly off
     * [TransactionDao.observeForAccount] (a genuine Room query Flow, not a one-shot snapshot) so it
     * re-emits the moment any transaction anywhere changes — including a settlement recorded on a
     * completely different account — the same way [observeSplitRecoveredTotal] already does for
     * the account-level balance. Without this, the balance figure would update live while this
     * per-row figure sat stale until the screen was reopened.
     */
    fun observeSplitTotalOverrides(accountId: Long): Flow<Map<Long, Long>> =
        transactionDao.observeForAccount(accountId).map { txns ->
            txns.mapNotNull { txn -> splitLinkedRemaining(txn)?.let { remaining -> txn.id to remaining } }.toMap()
        }

    /**
     * Split-related display facts for one account, kept in a single flow:
     *  - [SplitAccountInfo.effectiveCosts]: for each Me-paid Split total, what it really costs me
     *    right now (own share + what others still owe) — the figure the balance uses, not the full
     *    amount fronted. Lets "Spent this month" on Me count a split at its real cost.
     *  - [SplitAccountInfo.payBackIds]: the "I owe the payer" share transactions — a split someone
     *    else paid, recorded on that person's account. I never received that money, so the UI shows
     *    them as owed (-) in a pay-back colour rather than as a green received amount.
     */
    fun observeSplitAccountInfo(accountId: Long): Flow<SplitAccountInfo> =
        transactionDao.observeForAccount(accountId).map { txns ->
            val costs = mutableMapOf<Long, Long>()
            val payBack = mutableSetOf<Long>()
            for (txn in txns) {
                if (txn.type == TransactionType.SPENT) {
                    val record = splitDao.findByMeTransactionId(txn.id) ?: continue
                    costs[txn.id] = splitBalanceRemaining(txn, record)
                } else if (txn.type == TransactionType.RECEIVED && !txn.isRepayment) {
                    val record = splitDao.findByParticipantTransactionId(txn.id) ?: continue
                    if (record.record.meTransactionId == null) payBack.add(txn.id)
                }
            }
            SplitAccountInfo(costs, payBack)
        }

    /** One-shot suspend snapshot of [observeSplitTotalOverrides] — used where a Flow isn't convenient (e.g. building a confirmation dialog). */
    suspend fun computeSplitTotalOverrides(accountId: Long): Map<Long, Long> {
        val overrides = mutableMapOf<Long, Long>()
        for (txn in transactionDao.getForAccountOnce(accountId)) {
            val remaining = splitLinkedRemaining(txn) ?: continue
            overrides[txn.id] = remaining
        }
        return overrides
    }

    /**
     * Total amount recovered so far via Split-linked "Me" totals in this account — i.e. how much
     * of the original outlay other participants have actually paid back on their own accounts.
     * This is what [observeAccountSummary]/[observeAccountSummaryById] subtract from the raw
     * Spent sum, since that recovery has no transaction of its own in *this* account to naturally
     * offset it (unlike a normal same-account settlement, where the real repayment transaction
     * already counts on its own and doesn't need this adjustment).
     */
    private fun observeSplitRecoveredTotal(accountId: Long): Flow<Long> =
        transactionDao.observeForAccount(accountId).map { txns ->
            txns.sumOf { txn ->
                if (txn.type != TransactionType.SPENT) 0L
                else splitDao.findByMeTransactionId(txn.id)?.let { record -> txn.amountMinor - splitBalanceRemaining(txn, record) } ?: 0L
            }
        }

    /**
     * Computes each participant's recovered/remaining amount (by looking up their linked
     * transaction's live settlement state, never a stored value) and the split's overall status —
     * ACTIVE (nothing recovered yet), PARTIALLY_SETTLED, or FULLY_SETTLED once every recoverable
     * share is in.
     */
    suspend fun computeSplitStatus(split: com.palan.hisaab.data.dao.SplitRecordWithParticipants): SplitStatusSummary {
        var totalRecovered = 0L
        var totalRemaining = 0L
        val statuses = split.participants.map { p ->
            when {
                p.isPayer -> SplitParticipantStatus(p.name, p.amountMinor, isPayer = true, recorded = p.recorded, recoveredMinor = 0L, remainingMinor = 0L, settled = true, transactionId = p.transactionId)
                !p.recorded || p.transactionId == null -> SplitParticipantStatus(p.name, p.amountMinor, isPayer = false, recorded = false, recoveredMinor = 0L, remainingMinor = 0L, settled = false, transactionId = null)
                else -> {
                    val linked = transactionDao.getById(p.transactionId)
                    if (linked == null) {
                        SplitParticipantStatus(p.name, p.amountMinor, isPayer = false, recorded = true, recoveredMinor = 0L, remainingMinor = p.amountMinor, settled = false, transactionId = p.transactionId)
                    } else {
                        val remaining = remainingOf(linked)
                        val recovered = (p.amountMinor - remaining).coerceAtLeast(0L)
                        totalRecovered += recovered
                        totalRemaining += remaining
                        SplitParticipantStatus(p.name, p.amountMinor, isPayer = false, recorded = true, recoveredMinor = recovered, remainingMinor = remaining, settled = remaining <= 0L, transactionId = p.transactionId)
                    }
                }
            }
        }
        val overall = when {
            totalRemaining <= 0L && statuses.any { !it.isPayer && it.recorded } -> SplitOverallStatus.FULLY_SETTLED
            totalRecovered > 0L -> SplitOverallStatus.PARTIALLY_SETTLED
            else -> SplitOverallStatus.ACTIVE
        }
        return SplitStatusSummary(split.record, statuses, totalRecovered, totalRemaining, overall)
    }

    /**
     * If [transactionId] belongs to a Split — either the payer's combined total or a single
     * participant's own linked share — returns that split's full record. Used so tapping any
     * Split-related transaction opens Split Details instead of the generic Edit Transaction
     * dialog; null means it's just an ordinary transaction.
     */
    suspend fun findSplitForTransaction(transactionId: Long): com.palan.hisaab.data.dao.SplitRecordWithParticipants? =
        splitDao.findByMeTransactionId(transactionId) ?: splitDao.findByParticipantTransactionId(transactionId)

    /** Live, always-current status for one split — Split Details reads from this so it updates the moment a linked settlement happens anywhere, not just when this split's own rows change. */
    fun observeSplitStatus(splitId: Long): Flow<SplitStatusSummary?> =
        splitDao.observeById(splitId).combine(transactionDao.observeChangeMarker()) { record, _ ->
            record?.let { computeSplitStatus(it) }
        }

    /** Every repayment applied against [targetTransactionId], oldest first — the "Settlement History" list on Split Details. */
    suspend fun getSettlementHistory(targetTransactionId: Long): List<Pair<Transaction, Long>> =
        repaymentAllocationDao.getForTarget(targetTransactionId)
            .mapNotNull { alloc -> transactionDao.getById(alloc.repaymentTransactionId)?.let { it to alloc.allocatedAmountMinor } }
            .sortedBy { (t, _) -> t.date ?: 0L }

    /**
     * Renames a Split — updates the description on the SplitRecord and every transaction linked
     * to it (the payer's combined total and each participant's own share), so the name stays
     * consistent everywhere it's shown. Amounts, participants, and the payer are intentionally
     * not editable here: changing those after settlements have already happened against the
     * original shares would require re-deriving every allocation, which risks silently
     * misrepresenting money that's already moved.
     */
    suspend fun renameSplit(splitId: Long, newDescription: String): Unit = db.withTransaction {
        val record = splitDao.getRecordById(splitId) ?: return@withTransaction
        val label = newDescription.trim().ifBlank { record.description }
        splitDao.updateRecord(record.copy(description = label))
        record.meTransactionId?.let { id -> transactionDao.getById(id)?.let { transactionDao.update(it.copy(description = label)) } }
        for (p in splitDao.getParticipantsForSplit(splitId)) {
            val txnId = p.transactionId ?: continue
            transactionDao.getById(txnId)?.let { transactionDao.update(it.copy(description = label)) }
        }
    }

    /**
     * Deletes a Split and everything it posted: the payer's combined "Me" total and each
     * participant's own share transaction, wherever they live, along with the split record itself.
     * Repayments that existed only to settle those shares (e.g. the "Repayment of X" created when a
     * share was marked settled, or a Settle Hisaab amount that was fully allocated to them) are
     * removed too, so no orphan repayment is left moving a balance. A repayment that also covered
     * something else, or that had extra unallocated money, is kept — only its link to the deleted
     * share goes away. Balances are derived from transactions, so they recalculate on their own.
     * All-or-nothing. Accounts that were created just for the split are left in place (possibly empty).
     */
    suspend fun deleteSplit(splitId: Long): Unit = db.withTransaction {
        val record = splitDao.getRecordById(splitId) ?: return@withTransaction
        val participants = splitDao.getParticipantsForSplit(splitId)
        val linkedIds = (listOfNotNull(record.meTransactionId) + participants.mapNotNull { it.transactionId }).distinct()

        // Work out which repayments covered these shares, and how much of each was aimed at them.
        val removedPerRepayment = mutableMapOf<Long, Long>()
        for (id in linkedIds) {
            for (alloc in repaymentAllocationDao.getForTarget(id)) {
                removedPerRepayment[alloc.repaymentTransactionId] =
                    (removedPerRepayment[alloc.repaymentTransactionId] ?: 0L) + alloc.allocatedAmountMinor
            }
        }
        val repaymentsToDelete = mutableListOf<Transaction>()
        for ((repaymentId, removedAmount) in removedPerRepayment) {
            val repayment = transactionDao.getById(repaymentId) ?: continue
            if (linkedIds.contains(repaymentId)) continue
            val allocatedElsewhere = repaymentAllocationDao.getForRepayment(repaymentId)
                .filter { it.targetTransactionId !in linkedIds }
                .sumOf { it.allocatedAmountMinor }
            if (allocatedElsewhere == 0L && repayment.amountMinor <= removedAmount) repaymentsToDelete.add(repayment)
        }

        for (id in linkedIds) transactionDao.getById(id)?.let { transactionDao.delete(it) } // allocations cascade
        for (repayment in repaymentsToDelete) transactionDao.getById(repayment.id)?.let { transactionDao.delete(it) }
        splitDao.deleteRecord(record) // participants cascade
    }

    private suspend fun getOrCreateMeAccount(): Long {
        val existing = accountDao.getAllOnce().firstOrNull { it.name.equals("Me", ignoreCase = true) }
        return existing?.id ?: accountDao.insert(Account(name = "Me"))
    }

    /** Full backup of every account, transaction, split, and repayment allocation as JSON (Export Backup). */
    suspend fun exportAllToJson(): String = buildBackupJson(accountIds = null, onlyTransactionIds = null)

    /**
     * Single-account export — same format and same code path as the full backup, just scoped to
     * one account. [onlyTransactionIds], when given, restricts it further to just those
     * transactions ("export selected"); splits and repayment allocations are included whenever
     * the transactions they link are, so relationships survive a partial export too.
     */
    suspend fun exportAccountToJson(accountId: Long, onlyTransactionIds: Set<Long>? = null): String =
        buildBackupJson(accountIds = setOf(accountId), onlyTransactionIds = onlyTransactionIds)

    /**
     * Backup JSON, version 2. Database row ids don't survive a restore (everything is re-inserted
     * and gets new ids), so every transaction is written with a stable "key" and the splits and
     * repayment allocations reference those keys instead of raw ids — [restoreFromBackupJson]
     * rebuilds the links through them. Only links whose both ends are in the export are written,
     * so a partial export never contains a dangling reference.
     */
    private suspend fun buildBackupJson(accountIds: Set<Long>?, onlyTransactionIds: Set<Long>?): String {
        val accounts = accountDao.getAllOnce().filter { accountIds == null || it.id in accountIds }
        val keyForTxnId = mutableMapOf<Long, String>()
        val accountsArr = org.json.JSONArray()
        accounts.forEachIndexed { ai, acc ->
            val accObj = org.json.JSONObject()
            accObj.put("name", acc.name)
            accObj.put("phoneNumber", acc.phoneNumber ?: org.json.JSONObject.NULL)
            accObj.put("pinned", acc.pinned)
            val txnArr = org.json.JSONArray()
            transactionDao.getForAccountOnce(acc.id)
                .filter { onlyTransactionIds == null || it.id in onlyTransactionIds }
                .forEachIndexed { ti, t ->
                    val key = "a${ai}_t${ti}"
                    keyForTxnId[t.id] = key
                    val tObj = org.json.JSONObject()
                    tObj.put("key", key)
                    tObj.put("type", t.type.name)
                    tObj.put("amountMinor", t.amountMinor)
                    tObj.put("description", t.description)
                    tObj.put("date", t.date ?: org.json.JSONObject.NULL)
                    tObj.put("category", t.category ?: org.json.JSONObject.NULL)
                    tObj.put("settled", t.settled)
                    tObj.put("isRepayment", t.isRepayment)
                    tObj.put("isLoan", t.isLoan)
                    tObj.put("starred", t.starred)
                    tObj.put("pinned", t.pinned)
                    tObj.put("archived", t.archived)
                    tObj.put("externalId", t.externalId ?: org.json.JSONObject.NULL)
                    tObj.put("upiSource", t.upiSource ?: org.json.JSONObject.NULL)
                    txnArr.put(tObj)
                }
            accObj.put("transactions", txnArr)
            accountsArr.put(accObj)
        }

        val splitsArr = org.json.JSONArray()
        for (split in splitDao.getAllOnce()) {
            val meKey = split.record.meTransactionId?.let { keyForTxnId[it] }
            val participantKeys = split.participants.map { p -> p.transactionId?.let { keyForTxnId[it] } }
            if (meKey == null && participantKeys.all { it == null }) continue // nothing of this split is in the export
            val sObj = org.json.JSONObject()
            sObj.put("description", split.record.description)
            sObj.put("totalMinor", split.record.totalMinor)
            sObj.put("payerName", split.record.payerName)
            sObj.put("date", split.record.date)
            sObj.put("meTransactionKey", meKey ?: org.json.JSONObject.NULL)
            val pArr = org.json.JSONArray()
            split.participants.forEachIndexed { i, p ->
                val pObj = org.json.JSONObject()
                pObj.put("name", p.name)
                pObj.put("amountMinor", p.amountMinor)
                pObj.put("isPayer", p.isPayer)
                pObj.put("recorded", p.recorded)
                pObj.put("transactionKey", participantKeys[i] ?: org.json.JSONObject.NULL)
                pArr.put(pObj)
            }
            sObj.put("participants", pArr)
            splitsArr.put(sObj)
        }

        val allocationsArr = org.json.JSONArray()
        for (alloc in repaymentAllocationDao.getAllOnce()) {
            val repKey = keyForTxnId[alloc.repaymentTransactionId] ?: continue
            val targetKey = keyForTxnId[alloc.targetTransactionId] ?: continue
            val aObj = org.json.JSONObject()
            aObj.put("repaymentTransactionKey", repKey)
            aObj.put("targetTransactionKey", targetKey)
            aObj.put("allocatedAmountMinor", alloc.allocatedAmountMinor)
            allocationsArr.put(aObj)
        }

        val root = org.json.JSONObject()
        root.put("version", 2)
        root.put("scope", if (accountIds == null) "full" else "account")
        root.put("accounts", accountsArr)
        root.put("splits", splitsArr)
        root.put("repaymentAllocations", allocationsArr)
        root.put("exportedAt", System.currentTimeMillis())
        return root.toString(2)
    }

    /**
     * Restores a backup produced by [exportAllToJson] / [exportAccountToJson] — the one importer
     * behind Home, Settings, and single-account import. An account whose name already exists is
     * merged into rather than duplicated: each incoming transaction is matched one-to-one against
     * an existing identical one (type + amount + description + date + loan/repayment flags) and
     * skipped if found, so restoring the same file twice adds nothing. Skipped transactions still
     * count as "present", so splits and allocations that reference them relink to the existing
     * rows. An account's opening balance is never duplicated — if it already has one, the
     * incoming one is skipped whatever its amount. All-or-nothing.
     *
     * Older backups (no version field, no splits, no allocations, no isLoan) still load: missing
     * pieces simply default, and legacy LOAN_GIVEN/LOAN_TAKEN types map to SPENT/RECEIVED + isLoan
     * the same way MIGRATION_6_7 does for the database itself.
     */
    suspend fun restoreFromBackupJson(json: String): BackupRestoreResult = db.withTransaction {
        val root = org.json.JSONObject(json)
        val accountsArr = root.optJSONArray("accounts") ?: return@withTransaction BackupRestoreResult(0, 0, 0, 0, 0)
        val keyToId = mutableMapOf<String, Long>()
        var created = 0
        var merged = 0
        var added = 0
        var skipped = 0

        for (i in 0 until accountsArr.length()) {
            val accObj = accountsArr.getJSONObject(i)
            val name = accObj.optString("name").trim()
            if (name.isBlank()) continue
            val phone = accObj.optNullableString("phoneNumber")
            val existingAccount = accountDao.findByExactName(name)
            val accountId = existingAccount?.id ?: accountDao.insert(Account(name = name, phoneNumber = phone, pinned = accObj.optBoolean("pinned", false)))
            if (existingAccount != null) merged++ else created++
            val unmatched = if (existingAccount != null) transactionDao.getForAccountOnce(accountId).toMutableList() else mutableListOf()

            val txnArr = accObj.optJSONArray("transactions") ?: org.json.JSONArray()
            for (j in 0 until txnArr.length()) {
                val tObj = txnArr.getJSONObject(j)
                val rawType = tObj.getString("type")
                val legacyIsLoan = rawType == "LOAN_GIVEN" || rawType == "LOAN_TAKEN"
                val type = when (rawType) {
                    "LOAN_GIVEN" -> TransactionType.SPENT
                    "LOAN_TAKEN" -> TransactionType.RECEIVED
                    else -> runCatching { TransactionType.valueOf(rawType) }.getOrNull() ?: continue
                }
                val key = tObj.optString("key", "a${i}_t${j}")
                val amount = tObj.optLong("amountMinor", 0L)
                val description = tObj.optString("description", "")
                val date = if (tObj.isNull("date")) null else tObj.optLong("date")
                val isLoan = tObj.optBoolean("isLoan", legacyIsLoan)
                val isRepayment = tObj.optBoolean("isRepayment", false)

                val match = unmatched.firstOrNull {
                    if (type == TransactionType.INITIAL_BALANCE) it.type == TransactionType.INITIAL_BALANCE
                    else it.type == type && it.amountMinor == amount && it.date == date &&
                        it.description.equals(description, ignoreCase = true) &&
                        it.isLoan == isLoan && it.isRepayment == isRepayment
                }
                if (match != null) {
                    unmatched.remove(match)
                    keyToId[key] = match.id
                    skipped++
                } else {
                    keyToId[key] = transactionDao.insert(
                        Transaction(
                            accountId = accountId,
                            type = type,
                            amountMinor = amount,
                            description = description,
                            date = date,
                            category = tObj.optNullableString("category"),
                            settled = tObj.optBoolean("settled", false),
                            isRepayment = isRepayment,
                            isLoan = isLoan,
                            starred = tObj.optBoolean("starred", false),
                            pinned = tObj.optBoolean("pinned", false),
                            archived = tObj.optBoolean("archived", false),
                            externalId = if (tObj.isNull("externalId")) null else tObj.optString("externalId").takeIf { it.isNotBlank() },
                            upiSource = if (tObj.isNull("upiSource")) null else tObj.optString("upiSource").takeIf { it.isNotBlank() }
                        )
                    )
                    added++
                }
            }
        }

        var splitsRestored = 0
        val existingSplits = splitDao.getAllOnce().map { it.record }
        val splitsArr = root.optJSONArray("splits") ?: org.json.JSONArray()
        for (k in 0 until splitsArr.length()) {
            val sObj = splitsArr.getJSONObject(k)
            val description = sObj.optString("description", "Split")
            val totalMinor = sObj.optLong("totalMinor", 0L)
            val payerName = sObj.optString("payerName", "Me")
            val date = sObj.optLong("date", 0L)
            if (existingSplits.any { it.description == description && it.totalMinor == totalMinor && it.payerName == payerName && it.date == date }) continue
            val splitId = splitDao.insertRecord(
                SplitRecord(
                    description = description,
                    totalMinor = totalMinor,
                    payerName = payerName,
                    date = date,
                    meTransactionId = sObj.optNullableString("meTransactionKey")?.let { keyToId[it] }
                )
            )
            val pArr = sObj.optJSONArray("participants") ?: org.json.JSONArray()
            val participants = (0 until pArr.length()).map { idx ->
                val pObj = pArr.getJSONObject(idx)
                SplitParticipantRecord(
                    splitId = splitId,
                    name = pObj.optString("name"),
                    amountMinor = pObj.optLong("amountMinor", 0L),
                    isPayer = pObj.optBoolean("isPayer", false),
                    recorded = pObj.optBoolean("recorded", false),
                    transactionId = pObj.optNullableString("transactionKey")?.let { keyToId[it] }
                )
            }
            splitDao.insertParticipants(participants)
            splitsRestored++
        }

        val allocationsArr = root.optJSONArray("repaymentAllocations") ?: org.json.JSONArray()
        for (k in 0 until allocationsArr.length()) {
            val aObj = allocationsArr.getJSONObject(k)
            val repaymentId = aObj.optNullableString("repaymentTransactionKey")?.let { keyToId[it] } ?: continue
            val targetId = aObj.optNullableString("targetTransactionKey")?.let { keyToId[it] } ?: continue
            val amount = aObj.optLong("allocatedAmountMinor", 0L)
            val alreadyThere = repaymentAllocationDao.getForTarget(targetId)
                .any { it.repaymentTransactionId == repaymentId && it.allocatedAmountMinor == amount }
            if (!alreadyThere) {
                repaymentAllocationDao.insert(
                    RepaymentAllocation(repaymentTransactionId = repaymentId, targetTransactionId = targetId, allocatedAmountMinor = amount)
                )
            }
        }

        BackupRestoreResult(created, merged, added, skipped, splitsRestored)
    }

    /** Kept for existing callers — see [restoreFromBackupJson]. Returns how many accounts were created or merged into. */
    suspend fun importFromJson(json: String): Int =
        restoreFromBackupJson(json).let { it.accountsCreated + it.accountsMerged }

    /** Looks up an existing account by exact (case-insensitive) name — used before an import creates a new account, so the user can be asked to merge instead of silently duplicating it. */
    suspend fun findAccountByName(name: String): Account? = accountDao.findByExactName(name.trim())

    /** Recreates an account + its transactions from a parsed "Share as Text" export. Always creates a new account (never merges into an existing one) — used for "Create Separate Account" once the caller has already checked [findAccountByName] and asked the user. */
    suspend fun importParsedHisab(parsed: com.palan.hisaab.util.ParsedHisab): Long {
        val accountId = accountDao.insert(Account(name = parsed.accountName))
        if (parsed.initialBalanceMinor != 0L) {
            transactionDao.insert(
                Transaction(
                    accountId = accountId,
                    type = TransactionType.INITIAL_BALANCE,
                    amountMinor = parsed.initialBalanceMinor,
                    description = "Initial Balance",
                    date = System.currentTimeMillis()
                )
            )
        }
        parsed.transactions.forEach { txn ->
            transactionDao.insert(
                Transaction(
                    accountId = accountId,
                    type = if (txn.isSpent) TransactionType.SPENT else TransactionType.RECEIVED,
                    amountMinor = txn.amountMinor,
                    description = txn.description,
                    date = txn.dateMillis,
                    settled = txn.isSettled,
                    isLoan = txn.isLoan
                )
            )
        }
        return accountId
    }

    /**
     * Merges a parsed "Share as Text" import into an already-existing [accountId] instead of
     * creating a duplicate account — used for "Merge with Existing Account". Balances recalculate
     * automatically since they're always derived live from the transactions table; nothing needs
     * to be rewritten on the existing rows.
     *
     * Before inserting each imported transaction, it's compared against every transaction already
     * in the account by date + amount + description + type — an exact match on all four is treated
     * as the same transaction re-appearing (e.g. importing the same export twice, or two exports
     * with overlapping date ranges) and is skipped rather than added again. Returns the count of
     * transactions actually added.
     */
    suspend fun mergeParsedHisab(accountId: Long, parsed: com.palan.hisaab.util.ParsedHisab): Int {
        val existing = transactionDao.getForAccountOnce(accountId)
        var added = 0
        parsed.transactions.forEach { txn ->
            val type = if (txn.isSpent) TransactionType.SPENT else TransactionType.RECEIVED
            val isDuplicate = existing.any {
                it.date == txn.dateMillis &&
                    it.amountMinor == txn.amountMinor &&
                    it.description.equals(txn.description, ignoreCase = true) &&
                    it.type == type &&
                    it.isLoan == txn.isLoan
            }
            if (!isDuplicate) {
                transactionDao.insert(
                    Transaction(
                        accountId = accountId,
                        type = type,
                        amountMinor = txn.amountMinor,
                        description = txn.description,
                        date = txn.dateMillis,
                        settled = txn.isSettled,
                        isLoan = txn.isLoan
                    )
                )
                added++
            }
        }
        return added
    }
}

data class SplitShare(
    val name: String,
    val amountMinor: Long,
    val existingAccountId: Long? = null,
    val isSelf: Boolean = false,
    /** Saved on the account if this share's account has to be created (e.g. a contact picked from the phone). */
    val phoneNumber: String? = null
)

/** What [HisaabRepository.applySplit] actually did: which accounts got a real transaction posted, and which participants' shares couldn't be (a debt between two people neither of whom is "Me"). */
data class SplitApplyResult(
    val postedToAccountIds: List<Long>,
    val unrecordedParticipants: List<String>
)

enum class SplitOverallStatus { ACTIVE, PARTIALLY_SETTLED, FULLY_SETTLED }

/** One participant's live settlement state within a split, for Split History. */
data class SplitParticipantStatus(
    val name: String,
    val amountMinor: Long,
    val isPayer: Boolean,
    val recorded: Boolean,
    val recoveredMinor: Long,
    val remainingMinor: Long,
    val settled: Boolean,
    /** The transaction id this participant's share actually posted to (their own account's Spent/Received entry, or the payer's combined total for the payer's own row) — null when [recorded] is false. Used to look up settlement history for this specific participant. */
    val transactionId: Long? = null
)

/** A split's full live status, for Split History — see [HisaabRepository.computeSplitStatus]. */
data class SplitStatusSummary(
    val record: SplitRecord,
    val participants: List<SplitParticipantStatus>,
    val totalRecoveredMinor: Long,
    val totalRemainingMinor: Long,
    val overallStatus: SplitOverallStatus
)


/** What [HisaabRepository.restoreFromBackupJson] did, for the confirmation message after an import. */
data class BackupRestoreResult(
    val accountsCreated: Int,
    val accountsMerged: Int,
    val transactionsAdded: Int,
    val transactionsSkippedAsDuplicates: Int,
    val splitsRestored: Int
) {
    val accountsTotal: Int get() = accountsCreated + accountsMerged
}

/** JSON null, a missing key, and a blank string all read as "no value" — `optString` alone would turn a JSON null into the literal text "null". */
private fun org.json.JSONObject.optNullableString(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

/** See [HisaabRepository.observeSplitAccountInfo]. */
data class SplitAccountInfo(val effectiveCosts: Map<Long, Long>, val payBackIds: Set<Long>)

/** Name of the account Google Pay statements are imported into. */
const val UPI_ACCOUNT_NAME = "UPI"

/** Outcome of [HisaabRepository.importUpiStatement]; [accountId] is null when there was nothing to import. */
data class UpiImportResult(val accountId: Long?, val added: Int, val duplicates: Int, val linked: Int = 0)
