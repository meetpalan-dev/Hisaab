package com.palan.hisaab.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.RepaymentResult
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountUiState(
    val accountName: String = "",
    val phoneNumber: String? = null,
    val accountPhoto: String? = null,
    val initialBalance: Long = 0,
    val received: Long = 0,
    val spent: Long = 0,
    val loanGiven: Long = 0,
    val loanTaken: Long = 0,
    /** Every transaction of the account, archived ones included — exports and share always use this full list. */
    val transactions: List<Transaction> = emptyList(),
    /** Sum of repayment allocations applied against each loan transaction id so far — used to show partial-repayment progress and to compute each row's remaining amount. */
    val allocatedByTransactionId: Map<Long, Long> = emptyMap(),
    /** For a Split's combined "Me" total transaction (see HisaabRepository.applySplit), its live recomputed remaining amount — overrides the normal allocation-based calculation for that one transaction id. Updates live, including when the recovery happens on a different account entirely. */
    val splitTotalOverrides: Map<Long, Long> = emptyMap(),
    /** For a Me-paid Split total: what it really costs me (own share + what others still owe), as the balance counts it — not the full amount fronted. */
    val splitEffectiveCosts: Map<Long, Long> = emptyMap(),
    /** Split shares I owe back to whoever paid — shown as owed (-) in a pay-back colour, never as green received. */
    val splitPayBackIds: Set<Long> = emptySet()
) {
    val balance: Long get() = initialBalance + received - spent + loanGiven - loanTaken
    val hasLoans: Boolean get() = loanGiven != 0L || loanTaken != 0L

    /**
     * How much of a transaction is still unpaid via detailed repayment allocations — 0 for
     * a repayment transaction itself and for fully-settled ones. Applies to any Received,
     * Spent, Loan Given, or (legacy) Loan Taken transaction, since any of them can now be
     * the target of a "Repayment / Settle Hisaab" allocation, not just loans. For a Split's
     * combined "Me" total, uses the live cross-account [splitTotalOverrides] value instead.
     */
    fun remainingFor(t: Transaction): Long {
        if (t.isRepayment || t.type == TransactionType.INITIAL_BALANCE) return 0L
        if (t.settled) return 0L
        splitTotalOverrides[t.id]?.let { return it }
        val allocated = allocatedByTransactionId[t.id] ?: 0L
        return (t.amountMinor - allocated).coerceAtLeast(0L)
    }

    /** True once some (but not all) of a transaction's amount has been repaid via allocations (or, for a Split total, settled elsewhere). */
    fun isPartiallyPaid(t: Transaction): Boolean {
        if (t.isRepayment || t.type == TransactionType.INITIAL_BALANCE) return false
        if (t.settled) return false
        splitTotalOverrides[t.id]?.let { remaining -> return remaining in 1 until t.amountMinor }
        val allocated = allocatedByTransactionId[t.id] ?: 0L
        return allocated > 0L && allocated < t.amountMinor
    }

    /** Active = outstanding, not yet cleared. Cleared = manually or fully settled. Applies uniformly to every transaction type. Archived transactions are hidden from all three tabs (see [archivedTransactions]). */
    /**
     * Cleared = marked settled, a repayment (a settlement record, never an outstanding item in its own right), or a Me-paid Split total that nobody owes anything on any more
     * ([splitTotalOverrides] reads 0) — what's left of such a total is just my own share, which I
     * covered myself, so it shouldn't sit in Active as an unpaid remainder.
     */
    fun isCleared(t: Transaction): Boolean = t.settled || t.isRepayment || splitTotalOverrides[t.id] == 0L

    val unarchivedTransactions: List<Transaction> get() = transactions.filter { !it.archived }
    val activeTransactions: List<Transaction> get() = transactions.filter { !isCleared(it) && !it.archived }
    val clearedTransactions: List<Transaction> get() = transactions.filter { isCleared(it) && !it.archived }
    val archivedTransactions: List<Transaction> get() = transactions.filter { it.archived }
    /** Every starred transaction, whatever its tab or archive state. */
    val starredTransactions: List<Transaction> get() = transactions.filter { it.starred }
}

class AccountViewModel(
    private val repository: HisaabRepository,
    private val accountId: Long
) : ViewModel() {

    val uiState: StateFlow<AccountUiState> = combine(
        repository.observeTransactions(accountId),
        repository.observeAccountSummaryById(accountId),
        repository.observeAllocatedSums(accountId),
        repository.observeSplitTotalOverrides(accountId),
        repository.observeSplitAccountInfo(accountId)
    ) { transactions, summary, allocated, splitOverrides, splitInfo ->
        AccountUiState(
            accountName = summary.account.name,
            phoneNumber = summary.account.phoneNumber,
            accountPhoto = summary.account.photoPath,
            initialBalance = summary.initialBalance,
            received = summary.received,
            spent = summary.spent,
            loanGiven = summary.loanGiven,
            loanTaken = summary.loanTaken,
            transactions = transactions.filter { it.type != TransactionType.INITIAL_BALANCE },
            allocatedByTransactionId = allocated,
            splitTotalOverrides = splitOverrides,
            splitEffectiveCosts = splitInfo.effectiveCosts,
            splitPayBackIds = splitInfo.payBackIds
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountUiState())

    fun addTransaction(
        type: TransactionType,
        amountMinor: Long,
        description: String,
        date: Long?,
        category: String?,
        isLoan: Boolean = false,
        photoPath: String? = null,
        starred: Boolean = false,
        pinned: Boolean = false,
        onAdded: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val newId = repository.addTransaction(
                Transaction(
                    accountId = accountId,
                    type = type,
                    amountMinor = amountMinor,
                    description = description,
                    date = date,
                    category = category,
                    isLoan = isLoan,
                    photoPath = photoPath,
                    starred = starred,
                    pinned = pinned
                )
            )
            onAdded(newId)
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch { repository.updateTransaction(transaction) }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch { repository.deleteTransaction(transaction) }
    }

    fun setStarred(transaction: Transaction, starred: Boolean) {
        viewModelScope.launch { repository.setStarred(transaction.id, starred) }
    }

    fun setPinned(transaction: Transaction, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(transaction.id, pinned) }
    }

    fun setArchived(transaction: Transaction, archived: Boolean) {
        viewModelScope.launch { repository.setArchived(transaction.id, archived) }
    }

    /** Toggles any transaction between Active and Cleared — used by the Edit Transaction button. */
    fun toggleSettled(transaction: Transaction) {
        viewModelScope.launch { repository.toggleSettled(transaction) }
    }

    /** Sets a transaction's Active/Cleared status explicitly — used by the swipe gesture and its Undo. */
    fun setSettled(transaction: Transaction, settled: Boolean) {
        viewModelScope.launch { repository.setSettled(transaction, settled) }
    }

    /**
     * "Settle Hisaab": records the real amount paid/received and automatically applies it
     * against this account's outstanding hisaab, oldest-first — no manual picking required.
     */
    fun settleHisaab(
        type: TransactionType,
        amountMinor: Long,
        description: String,
        date: Long?,
        onDone: (RepaymentResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.settleHisaab(accountId, type, amountMinor, description, date)
            onDone(result)
        }
    }

    fun setInitialBalance(amountMinor: Long, date: Long) {
        viewModelScope.launch { repository.setInitialBalance(accountId, amountMinor, date) }
    }

    /** Sets or clears (null) the account's photo. */
    fun setPhoto(photoPath: String?) {
        viewModelScope.launch { repository.setAccountPhoto(accountId, photoPath) }
    }

    fun updateDetails(newName: String, phoneNumber: String?) {
        viewModelScope.launch {
            val acc = com.palan.hisaab.data.entity.Account(id = accountId, name = uiState.value.accountName)
            repository.updateAccountDetails(acc, newName, phoneNumber)
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            val acc = com.palan.hisaab.data.entity.Account(id = accountId, name = uiState.value.accountName)
            repository.deleteAccount(acc)
            onDone()
        }
    }
}
