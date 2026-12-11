package com.palan.hisaab.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.palan.hisaab.data.AccountSummary
import com.palan.hisaab.data.SplitStatusSummary
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.dao.TransactionWithAccount
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.entity.Account
import com.palan.hisaab.util.Money
import com.palan.hisaab.util.ParsedHisab
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repository: HisaabRepository) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    val query: StateFlow<String> = searchQuery

    fun onQueryChange(q: String) { searchQuery.value = q }

    // -- Transaction History mode ("History realm") --
    private val historyModeFlow = MutableStateFlow(false)
    val historyMode: StateFlow<Boolean> = historyModeFlow

    /** Which history list is showing: true = Split Transaction, false = Singular Transaction. */
    private val showSplitsFlow = MutableStateFlow(true)
    val historyShowsSplits: StateFlow<Boolean> = showSplitsFlow

    /** Flips between the Accounts home and Transaction History. The search box is cleared on every switch since it searches something different in each. */
    fun toggleHistoryMode() {
        historyModeFlow.value = !historyModeFlow.value
        searchQuery.value = ""
    }

    fun setHistoryShowsSplits(splits: Boolean) {
        if (showSplitsFlow.value != splits) {
            showSplitsFlow.value = splits
            searchQuery.value = ""
        }
    }

    /** All non-split transactions across accounts, newest first, filtered by the search box. Only collected while History mode shows them. */
    val singularTransactions: StateFlow<List<TransactionWithAccount>> = searchQuery
        .flatMapLatest { q -> repository.observeSingularTransactions(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Split history (newest first, with live status), filtered by the search box on description, payer or participant name. */
    val splitHistory: StateFlow<List<SplitStatusSummary>> = combine(
        repository.observeSplitHistoryWithStatus(),
        searchQuery
    ) { splits, q ->
        val needle = q.trim()
        if (needle.isEmpty()) splits
        else splits.filter { s ->
            s.record.description.contains(needle, ignoreCase = true) ||
                s.record.payerName.contains(needle, ignoreCase = true) ||
                s.participants.any { it.name.contains(needle, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val accountsFlow = searchQuery.flatMapLatest { q ->
        if (q.isBlank()) repository.observeAccounts() else repository.searchAccounts(q)
    }

    /** Emits, per visible account, a live-updating balance summary. */
    val accountSummaries: StateFlow<List<AccountSummary>> = accountsFlow
        .flatMapLatest { accounts ->
            if (accounts.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(accounts.map { repository.observeAccountSummary(it) }) { it.toList() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun createAccount(name: String, startingBalanceRupees: String, phoneNumber: String = "", photoPath: String? = null, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val minor = Money.rupeeStringToMinor(startingBalanceRupees)
            val id = repository.createAccount(name, minor, phoneNumber, photoPath)
            onCreated(id)
        }
    }

    /**
     * Checks whether an account already exists with the same name as [parsed] before importing
     * it. If so, [onDuplicate] is invoked with the existing account so the UI can offer
     * Merge / Create Separate / Cancel instead of silently creating a duplicate; otherwise the
     * import proceeds immediately as a new account.
     */
    fun importHisab(parsed: ParsedHisab, onDuplicate: (Account) -> Unit, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            val existing = repository.findAccountByName(parsed.accountName)
            if (existing != null) {
                onDuplicate(existing)
            } else {
                onImported(repository.importParsedHisab(parsed))
            }
        }
    }

    /** "Create Separate Account" — imports as a brand-new account even though one with the same name already exists. */
    fun importHisabAsNewAccount(parsed: ParsedHisab, onImported: (Long) -> Unit) {
        viewModelScope.launch { onImported(repository.importParsedHisab(parsed)) }
    }

    /** "Merge with Existing Account" — adds the imported transactions into [accountId], skipping exact duplicates. */
    fun mergeHisab(accountId: Long, parsed: ParsedHisab, onMerged: (addedCount: Int) -> Unit) {
        viewModelScope.launch { onMerged(repository.mergeParsedHisab(accountId, parsed)) }
    }

    /** Every account (unfiltered), for the New Transaction window's account picker. */
    val allAccounts: StateFlow<List<Account>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Adds a transaction from the Home screen's New Transaction window. The target is the chosen
     * existing account, else an account whose name matches what was typed (case-insensitive), else
     * a brand-new account created right here (with [phone] if one was picked from contacts).
     * Reports the account's id so the screen can open it.
     */
    fun addTransaction(
        accountName: String,
        existingAccountId: Long?,
        phone: String?,
        newAccountPhoto: String? = null,
        type: TransactionType,
        amountMinor: Long,
        description: String,
        date: Long?,
        category: String?,
        isLoan: Boolean,
        photoPath: String? = null,
        starred: Boolean = false,
        pinned: Boolean = false,
        onDone: (accountId: Long, transactionId: Long) -> Unit
    ) {
        viewModelScope.launch {
            val name = accountName.trim()
            val accountId = existingAccountId
                ?: repository.getAllAccountsOnce().firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                ?: repository.createAccount(name, 0L, phone, newAccountPhoto)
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
            onDone(accountId, newId)
        }
    }

    // -- Actions on rows in the History lists --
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

    fun renameSplit(splitId: Long, description: String) {
        viewModelScope.launch { repository.renameSplit(splitId, description) }
    }

    fun deleteSplit(splitId: Long) {
        viewModelScope.launch { repository.deleteSplit(splitId) }
    }

    /** Pins (or unpins) several accounts at once from selection mode. */
    fun setAccountsPinned(accountIds: Set<Long>, pinned: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.setAccountsPinned(accountIds, pinned)
            onDone()
        }
    }

    /** Deletes several accounts at once (the protected "Me" account is skipped even if included). */
    fun deleteAccounts(accountIds: Set<Long>, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteAccounts(accountIds.toList())
            onDone()
        }
    }
}
