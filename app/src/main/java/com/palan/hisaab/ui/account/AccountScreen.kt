package com.palan.hisaab.ui.account

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.RepaymentResult
import com.palan.hisaab.data.SettingsRepository
import com.palan.hisaab.data.SwipeAction
import com.palan.hisaab.data.SwipeTab
import com.palan.hisaab.data.defaultSwipeConfig
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.addtransaction.AddEditTransactionDialog
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import com.palan.hisaab.ui.theme.Spacing
import com.palan.hisaab.util.HisabDocumentExporter
import com.palan.hisaab.util.Money
import com.palan.hisaab.util.toDisplayString
import com.palan.hisaab.viewmodel.AccountUiState
import com.palan.hisaab.viewmodel.AccountViewModel
import com.palan.hisaab.viewmodel.SettingsViewModel
import java.util.Date
import kotlin.math.roundToInt

private enum class HistoryFilter(val label: String) { ACTIVE("Active"), ALL("All"), CLEARED("Cleared") }

/** What the transaction area shows: the normal Active/All/Cleared tabs, or one of two focused views opened from the top bar. */
private enum class AccountView { TABS, STARRED, ARCHIVED }

/** Header label for transactions pinned to the top of a list. Never collides with a month label. */
private const val PINNED_GROUP = "Pinned"

private val StarAmber = Color(0xFFF2B53C)

/** A swipe only makes sense on a row it can change: Settle on an already-cleared one (or Restore on an active one) is simply not offered there. */
private fun SwipeAction.appliesTo(t: Transaction): Boolean = when (this) {
    SwipeAction.NONE -> false
    SwipeAction.SETTLE -> !t.settled
    SwipeAction.RESTORE -> t.settled
    else -> true
}

private enum class ShareKind { TEXT, EXCEL, JSON, PDF, IMAGE, WHATSAPP }

/** "August 2026" for a dated transaction, or "No Date" grouped last (the transaction list is already
 * sorted newest-date-first with nulls last, so this groupBy naturally yields months newest-first
 * with "No Date" trailing, matching the monthly-grouping spec). */
private fun monthGroupLabel(dateMillis: Long?): String {
    if (dateMillis == null) return "No Date"
    return java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(Date(dateMillis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    repository: HisaabRepository,
    settingsRepository: SettingsRepository,
    accountId: Long,
    onBack: () -> Unit,
    onOpenSplitDetails: (Long) -> Unit
) {
    val factory = remember {
        viewModelFactory { initializer { AccountViewModel(repository, accountId) } }
    }
    val viewModel: AccountViewModel = viewModel(factory = factory)
    val settingsFactory = remember {
        viewModelFactory { initializer { SettingsViewModel(settingsRepository) } }
    }
    val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
    val settings by settingsViewModel.settings.collectAsState()

    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showAddDialog by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var transactionPendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var showInitialBalanceDialog by remember { mutableStateOf(false) }
    var showEditAccountDialog by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showSelectionShareMenu by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(HistoryFilter.ACTIVE) }
    var accountView by remember { mutableStateOf(AccountView.TABS) }

    // "Settle Hisaab": amount entered -> automatically applied against outstanding hisaab -> confirmation.
    var repaymentResult by remember { mutableStateOf<RepaymentResult?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Quick manual settlement (swipe gesture): applies the change immediately, then offers
    // a brief Undo via snackbar that flips it straight back — never deletes the transaction.
    // The Undo offer itself is skippable via Settings; the swipe gesture (and confirmation
    // prompt before settling) are too.
    var pendingSwipeSettle by remember { mutableStateOf<Transaction?>(null) }

    fun applySettle(txn: Transaction, newSettled: Boolean) {
        viewModel.setSettled(txn, newSettled)
        if (settings.undoEnabled) {
            coroutineScope.launch {
                val message = if (newSettled) "Marked \"${txn.description}\" as settled" else "Restored \"${txn.description}\" to active"
                val result = snackbarHostState.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.setSettled(txn, !newSettled)
                }
            }
        }
    }

    fun handleQuickSettle(txn: Transaction, newSettled: Boolean) {
        if (newSettled && settings.confirmBeforeSettle) {
            pendingSwipeSettle = txn
        } else {
            applySettle(txn, newSettled)
        }
    }

    /** Applies a star/pin/archive change straight away, with the same brief Undo the settle swipe offers (skippable via Settings). */
    fun applyFlag(message: String, newValue: Boolean, apply: (Boolean) -> Unit) {
        apply(newValue)
        if (settings.undoEnabled) {
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) apply(!newValue)
            }
        }
    }

    fun performSwipe(txn: Transaction, action: SwipeAction) {
        when (action) {
            SwipeAction.NONE -> Unit
            SwipeAction.SETTLE -> handleQuickSettle(txn, true)
            SwipeAction.RESTORE -> handleQuickSettle(txn, false)
            SwipeAction.STAR -> applyFlag(
                if (txn.starred) "Removed star from \"${txn.description}\"" else "Starred \"${txn.description}\"",
                !txn.starred
            ) { viewModel.setStarred(txn, it) }
            SwipeAction.PIN -> applyFlag(
                if (txn.pinned) "Unpinned \"${txn.description}\"" else "Pinned \"${txn.description}\" to the top",
                !txn.pinned
            ) { viewModel.setPinned(txn, it) }
            SwipeAction.ARCHIVE -> applyFlag(
                if (txn.archived) "Unarchived \"${txn.description}\"" else "Archived \"${txn.description}\"",
                !txn.archived
            ) { viewModel.setArchived(txn, it) }
            // Always confirmed, and never allowed on a Split's transactions — those are only managed from Split Details.
            SwipeAction.DELETE -> coroutineScope.launch {
                if (repository.findSplitForTransaction(txn.id) != null) {
                    snackbarHostState.showSnackbar("Split transactions can't be deleted here — open the split to manage it")
                } else {
                    transactionPendingDelete = txn
                }
            }
        }
    }

    val tabTransactions = when (accountView) {
        AccountView.STARRED -> state.starredTransactions
        AccountView.ARCHIVED -> state.archivedTransactions
        AccountView.TABS -> when (filter) {
            HistoryFilter.ACTIVE -> state.activeTransactions
            HistoryFilter.ALL -> state.unarchivedTransactions
            HistoryFilter.CLEARED -> state.clearedTransactions
        }
    }.let { if (settings.sortNewestFirst) it else it.reversed() }
    // Pinned transactions stay on top of whatever list is showing (sortedByDescending is stable, so
    // both the pinned block and the rest keep the chosen date order).
    val visibleTransactions = tabTransactions.sortedByDescending { it.pinned }

    // Each tab has its own swipe assignments (Settings > Swipe Gestures); the Starred and Archived
    // views follow the All tab's. The master switch turns every swipe off, and so does selecting.
    val swipeTab = when (accountView) {
        AccountView.TABS -> when (filter) {
            HistoryFilter.ACTIVE -> SwipeTab.ACTIVE
            HistoryFilter.ALL -> SwipeTab.ALL
            HistoryFilter.CLEARED -> SwipeTab.CLEARED
        }
        else -> SwipeTab.ALL
    }
    val swipeConfig = settings.swipeActions[swipeTab] ?: defaultSwipeConfig(swipeTab)
    val swipesOn = settings.swipeToSettleEnabled && !selectionMode
    // Month headers carry the select-the-whole-month checkboxes, so grouping is forced on while selecting.
    val groupedTransactions = remember(visibleTransactions, settings.groupByMonth, selectionMode) {
        if (settings.groupByMonth || selectionMode) {
            val groups = linkedMapOf<String, List<Transaction>>()
            val pinned = visibleTransactions.filter { it.pinned }
            if (pinned.isNotEmpty()) groups[PINNED_GROUP] = pinned
            visibleTransactions.filter { !it.pinned }.groupBy { monthGroupLabel(it.date) }.forEach { (month, txns) -> groups[month] = txns }
            groups
        } else linkedMapOf("" to visibleTransactions)
    }

    fun toggleSelected(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }
    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }
    androidx.activity.compose.BackHandler(enabled = selectionMode) { exitSelection() }
    androidx.activity.compose.BackHandler(enabled = !selectionMode && accountView != AccountView.TABS) { accountView = AccountView.TABS }

    fun sendText(text: String, viaWhatsApp: Boolean) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        if (!viaWhatsApp) {
            context.startActivity(Intent.createChooser(send, "Share ${state.accountName} Hisab"))
            return
        }
        val opened = listOf("com.whatsapp", "com.whatsapp.w4b").any { pkg ->
            runCatching { context.startActivity(Intent(send).apply { setPackage(pkg) }) }.isSuccess
        }
        if (!opened) coroutineScope.launch { snackbarHostState.showSnackbar("WhatsApp isn't installed on this device") }
    }

    /** One entry point for every share format, for the whole account or a selection — [transactions] is whatever should be included. */
    fun runShare(kind: ShareKind, transactions: List<Transaction>) {
        val wholeAccount = transactions.size == state.transactions.size
        val scopedState = if (wholeAccount) state else state.copy(transactions = transactions)
        val title = "Share ${state.accountName} Hisab"
        when (kind) {
            ShareKind.TEXT -> sendText(buildShareText(state, transactions), viaWhatsApp = false)
            ShareKind.WHATSAPP -> sendText(buildShareText(state, transactions), viaWhatsApp = true)
            ShareKind.EXCEL -> HisabDocumentExporter.shareFile(
                context, HisabDocumentExporter.createXlsx(context, state.accountName, state, transactions), HisabDocumentExporter.XLSX_MIME, title
            )
            ShareKind.JSON -> coroutineScope.launch {
                val ids = if (wholeAccount) null else transactions.map { it.id }.toSet()
                val json = repository.exportAccountToJson(accountId, ids)
                HisabDocumentExporter.shareFile(context, HisabDocumentExporter.createJsonFile(context, state.accountName, json), "application/json", title)
            }
            ShareKind.PDF -> HisabDocumentExporter.shareFile(
                context, HisabDocumentExporter.createPdf(context, state.accountName, scopedState), "application/pdf", title
            )
            ShareKind.IMAGE -> HisabDocumentExporter.shareFiles(
                context, HisabDocumentExporter.createImages(context, state.accountName, scopedState), "image/png", title
            )
        }
    }
    val selectedTransactions = state.transactions.filter { it.id in selectedIds }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    if (selectionMode) Text("${selectedIds.size} selected", fontWeight = FontWeight.SemiBold)
                    else Text(state.accountName.ifBlank { "…" }, fontWeight = FontWeight.SemiBold)
                },
                navigationIcon = {
                    if (selectionMode) {
                        IconButton(onClick = { exitSelection() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    // The message button follows the selection: while selecting, it sends only what's ticked.
                    val smsTransactions = if (selectionMode) selectedTransactions else state.transactions
                    IconButton(
                        onClick = {
                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = android.net.Uri.parse("smsto:${state.phoneNumber ?: ""}")
                                putExtra("sms_body", buildShareText(state, smsTransactions))
                            }
                            context.startActivity(smsIntent)
                        },
                        enabled = !state.phoneNumber.isNullOrBlank() && (!selectionMode || selectedIds.isNotEmpty())
                    ) {
                        Icon(Icons.Filled.Sms, contentDescription = "Send Hisab via SMS")
                    }

                    if (selectionMode) {
                        val allVisibleSelected = visibleTransactions.isNotEmpty() && visibleTransactions.all { it.id in selectedIds }
                        TextButton(onClick = {
                            selectedIds = if (allVisibleSelected) emptySet() else visibleTransactions.map { it.id }.toSet()
                        }) { Text(if (allVisibleSelected) "None" else "All") }
                        IconButton(onClick = { showSelectionShareMenu = true }, enabled = selectedIds.isNotEmpty()) {
                            Icon(Icons.Filled.Share, contentDescription = "Share selected")
                        }
                        DropdownMenu(expanded = showSelectionShareMenu, onDismissRequest = { showSelectionShareMenu = false }) {
                            ShareMenuItems(showWhatsApp = settings.showWhatsAppInShare) { kind ->
                                showSelectionShareMenu = false
                                runShare(kind, selectedTransactions)
                            }
                        }
                    } else {
                        val starredViewOpen = accountView == AccountView.STARRED
                        IconButton(onClick = { accountView = if (starredViewOpen) AccountView.TABS else AccountView.STARRED }) {
                            Icon(
                                if (starredViewOpen) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = if (starredViewOpen) "Hide starred transactions" else "Show starred transactions",
                                tint = if (starredViewOpen) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(onClick = { showShareMenu = true }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share Hisab")
                        }
                        DropdownMenu(expanded = showShareMenu, onDismissRequest = { showShareMenu = false }) {
                            ShareMenuItems(showWhatsApp = settings.showWhatsAppInShare) { kind ->
                                showShareMenu = false
                                runShare(kind, state.transactions)
                            }
                        }
                        IconButton(onClick = { showAccountMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = showAccountMenu, onDismissRequest = { showAccountMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Select transactions") },
                                onClick = {
                                    showAccountMenu = false
                                    selectionMode = true
                                    filter = HistoryFilter.ALL
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (accountView == AccountView.ARCHIVED) "Back to transactions" else "Archived transactions") },
                                onClick = {
                                    showAccountMenu = false
                                    accountView = if (accountView == AccountView.ARCHIVED) AccountView.TABS else AccountView.ARCHIVED
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Account") },
                                onClick = { showAccountMenu = false; showEditAccountDialog = true }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Add transaction")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            BalanceHeader(
                state = state,
                onEditInitialBalance = { showInitialBalanceDialog = true }
            )

            if (accountView != AccountView.TABS) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (accountView == AccountView.STARRED) "Starred transactions" else "Archived transactions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (accountView == AccountView.ARCHIVED) {
                            Text(
                                "Hidden from Active / All / Cleared. Still counted in the balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = { accountView = AccountView.TABS }) { Text("Done") }
                }
            } else if (state.transactions.isNotEmpty()) {
                TabRow(selectedTabIndex = filter.ordinal) {
                    HistoryFilter.entries.forEach { f ->
                        Tab(
                            selected = filter == f,
                            onClick = { filter = f },
                            text = { Text(f.label) }
                        )
                    }
                }
            }

            if (visibleTransactions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (accountView == AccountView.STARRED) "No starred transactions yet.\nStar one from its Edit screen or with a swipe."
                        else if (accountView == AccountView.ARCHIVED) "No archived transactions."
                        else if (state.transactions.isEmpty())
                            "No transactions yet.\nTap + to add Received, Spent, or a Loan."
                        else when (filter) {
                            HistoryFilter.CLEARED -> "Nothing cleared yet."
                            else -> "Nothing here."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.normal),
                    verticalArrangement = Arrangement.spacedBy(Spacing.tight)
                ) {
                    groupedTransactions.forEach { (month, txnsInMonth) ->
                        if (month.isNotEmpty()) {
                            item(key = "header_$month") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selectionMode) {
                                        val monthIds = txnsInMonth.map { it.id }
                                        val picked = monthIds.count { it in selectedIds }
                                        androidx.compose.material3.TriStateCheckbox(
                                            state = when (picked) {
                                                0 -> androidx.compose.ui.state.ToggleableState.Off
                                                monthIds.size -> androidx.compose.ui.state.ToggleableState.On
                                                else -> androidx.compose.ui.state.ToggleableState.Indeterminate
                                            },
                                            onClick = { selectedIds = if (picked == monthIds.size) selectedIds - monthIds.toSet() else selectedIds + monthIds }
                                        )
                                    }
                                    Text(
                                        month,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                    )
                                }
                            }
                        }
                        items(txnsInMonth, key = { it.id }) { txn ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selectionMode) {
                                    androidx.compose.material3.Checkbox(
                                        checked = txn.id in selectedIds,
                                        onCheckedChange = { toggleSelected(txn.id) }
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    SwipeableTransactionRow(
                                        transaction = txn,
                                        remainingMinor = state.remainingFor(txn),
                                        isPartiallyPaid = state.isPartiallyPaid(txn),
                                        showCategory = settings.showCategories,
                                        leftToRight = if (swipesOn) swipeConfig.leftToRight else SwipeAction.NONE,
                                        rightToLeft = if (swipesOn) swipeConfig.rightToLeft else SwipeAction.NONE,
                                        onClick = {
                                            if (selectionMode) {
                                                toggleSelected(txn.id)
                                            } else {
                                                coroutineScope.launch {
                                                    val split = repository.findSplitForTransaction(txn.id)
                                                    if (split != null) onOpenSplitDetails(split.record.id) else editingTransaction = txn
                                                }
                                            }
                                        },
                                        onSwipeAction = { action -> performSwipe(txn, action) }
                                    )
                                }
                            }
                        }
                    }
                    item { androidx.compose.foundation.layout.Spacer(Modifier.padding(40.dp)) }
                }
            }
        }
    }

    pendingSwipeSettle?.let { txn ->
        AlertDialog(
            onDismissRequest = { pendingSwipeSettle = null },
            title = { Text("Mark this transaction as settled?") },
            text = { Text(txn.description) },
            confirmButton = {
                TextButton(onClick = {
                    applySettle(txn, true)
                    pendingSwipeSettle = null
                }) { Text("Mark Settled") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSwipeSettle = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddDialog) {
        AddEditTransactionDialog(
            existing = null,
            autoFillTodayDate = settings.autoFillTodayDate,
            onDismiss = { showAddDialog = false },
            onSave = { type, amountMinor, description, date, category, isLoan ->
                viewModel.addTransaction(type, amountMinor, description, date, category, isLoan)
                showAddDialog = false
            },
            onStartRepayment = { type, amountMinor, description, date ->
                showAddDialog = false
                viewModel.settleHisaab(type, amountMinor, description, date) { result ->
                    repaymentResult = result
                }
            }
        )
    }

    editingTransaction?.let { txn ->
        AddEditTransactionDialog(
            existing = txn,
            autoFillTodayDate = settings.autoFillTodayDate,
            onDismiss = { editingTransaction = null },
            onSave = { type, amountMinor, description, date, category, isLoan ->
                val latest = state.transactions.firstOrNull { it.id == txn.id } ?: txn
                viewModel.updateTransaction(
                    latest.copy(type = type, amountMinor = amountMinor, description = description, date = date, category = category, isLoan = isLoan)
                )
                editingTransaction = null
            },
            onDelete = {
                transactionPendingDelete = txn
                editingTransaction = null
            },
            onToggleStar = if (txn.type != TransactionType.INITIAL_BALANCE) {
                {
                    viewModel.setStarred(txn, !txn.starred)
                    editingTransaction = null
                }
            } else null,
            onTogglePin = if (txn.type != TransactionType.INITIAL_BALANCE) {
                {
                    viewModel.setPinned(txn, !txn.pinned)
                    editingTransaction = null
                }
            } else null,
            onToggleArchive = if (txn.type != TransactionType.INITIAL_BALANCE) {
                {
                    viewModel.setArchived(txn, !txn.archived)
                    editingTransaction = null
                }
            } else null,
            onToggleSettled = if (txn.type != TransactionType.INITIAL_BALANCE) {
                {
                    viewModel.toggleSettled(txn)
                    editingTransaction = null
                }
            } else null
        )
    }

    repaymentResult?.let { result ->
        AlertDialog(
            onDismissRequest = { repaymentResult = null },
            title = { Text("Hisaab settled") },
            text = {
                Column {
                    Text("${Money.format(result.totalAllocatedMinor)} applied against outstanding hisaab")
                    result.cleared.forEach { Text("✓ ${it.description} — fully cleared") }
                    result.partiallyPaid.forEach { (t, remaining) -> Text("${t.description}: ${Money.format(remaining)} remaining") }
                    if (result.unallocatedMinor > 0L) {
                        Text("${Money.format(result.unallocatedMinor)} had no outstanding hisaab left to apply to")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { repaymentResult = null }) { Text("Done") }
            }
        )
    }

    transactionPendingDelete?.let { txn ->
        AlertDialog(
            onDismissRequest = { transactionPendingDelete = null },
            title = { Text("Delete this transaction?") },
            text = { Text(txn.description) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTransaction(txn)
                    transactionPendingDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { transactionPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showInitialBalanceDialog) {
        InitialBalanceDialog(
            currentMinor = state.initialBalance,
            onDismiss = { showInitialBalanceDialog = false },
            onSave = { minor, date ->
                viewModel.setInitialBalance(minor, date)
                showInitialBalanceDialog = false
            }
        )
    }

    if (showEditAccountDialog) {
        EditAccountDialog(
            currentName = state.accountName,
            currentPhone = state.phoneNumber,
            onDismiss = { showEditAccountDialog = false },
            onSave = { name, phone ->
                viewModel.updateDetails(name, phone)
                showEditAccountDialog = false
            },
            onDeleteAccount = {
                showEditAccountDialog = false
                showDeleteAccountConfirm = true
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text("Delete ${state.accountName}?") },
            text = { Text("This permanently deletes the account and all its transactions.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAccountConfirm = false
                    viewModel.deleteAccount(onBack)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BalanceHeader(state: AccountUiState, onEditInitialBalance: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(Spacing.normal),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Current Balance", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = Money.format(state.balance),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = if (state.balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn(
                    label = "Initial Balance",
                    value = Money.format(state.initialBalance),
                    modifier = Modifier.clickable { onEditInitialBalance() }
                )
                StatColumn(label = "Received", value = Money.format(state.received), valueColor = GreenReceived)
                StatColumn(label = "Spent", value = Money.format(state.spent), valueColor = RedSpent)
            }
            if (state.hasLoans) {
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatColumn(label = "They owe you (Loan Given)", value = Money.format(state.loanGiven), valueColor = GreenReceived)
                    StatColumn(label = "You owe (Loan Taken)", value = Money.format(state.loanTaken), valueColor = RedSpent)
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, modifier: Modifier = Modifier, valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

private class SwipeVisual(val label: String, val icon: ImageVector, val color: Color)

@Composable
private fun swipeVisual(action: SwipeAction, t: Transaction): SwipeVisual = when (action) {
    SwipeAction.SETTLE -> SwipeVisual("Settle", Icons.Filled.Check, GreenReceived)
    SwipeAction.RESTORE -> SwipeVisual("Restore", Icons.Filled.Restore, MaterialTheme.colorScheme.primary)
    SwipeAction.STAR -> SwipeVisual(if (t.starred) "Unstar" else "Star", if (t.starred) Icons.Filled.StarBorder else Icons.Filled.Star, StarAmber)
    SwipeAction.PIN -> SwipeVisual(if (t.pinned) "Unpin" else "Pin", Icons.Filled.PushPin, MaterialTheme.colorScheme.primary)
    SwipeAction.ARCHIVE -> SwipeVisual(if (t.archived) "Unarchive" else "Archive", if (t.archived) Icons.Filled.Unarchive else Icons.Filled.Archive, MaterialTheme.colorScheme.onSurfaceVariant)
    SwipeAction.DELETE -> SwipeVisual("Delete", Icons.Filled.Delete, MaterialTheme.colorScheme.error)
    SwipeAction.NONE -> SwipeVisual("", Icons.Filled.Check, Color.Transparent)
}

/**
 * Wraps [TransactionRow] with configurable swipe gestures — [leftToRight] fires when the row is
 * dragged toward the right edge, [rightToLeft] toward the left (Settings > Swipe Gestures, per
 * tab). Implemented directly on [Modifier.draggable] rather than the material3 SwipeToDismissBox —
 * this gives explicit control over the trigger distance and, since `draggable` is locked to
 * [Orientation.Horizontal], it never competes with the LazyColumn's vertical scroll and never
 * blocks the row's own tap-to-edit click. A direction whose action doesn't apply to this row
 * (Settle on a cleared one, Restore on an active one) or is NONE can't be dragged at all. The row
 * always springs back after firing [onSwipeAction]; the action itself decides what happens (a
 * Delete, for instance, only opens a confirmation).
 */
@Composable
private fun SwipeableTransactionRow(
    transaction: Transaction,
    remainingMinor: Long,
    isPartiallyPaid: Boolean,
    showCategory: Boolean,
    leftToRight: SwipeAction,
    rightToLeft: SwipeAction,
    onClick: () -> Unit,
    onSwipeAction: (SwipeAction) -> Unit
) {
    val right = if (leftToRight.appliesTo(transaction)) leftToRight else SwipeAction.NONE
    val left = if (rightToLeft.appliesTo(transaction)) rightToLeft else SwipeAction.NONE
    if (right == SwipeAction.NONE && left == SwipeAction.NONE) {
        TransactionRow(transaction, remainingMinor, isPartiallyPaid, showCategory, onClick)
        return
    }
    val offsetX = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val triggerPx = with(density) { 88.dp.toPx() }
    val maxDragPx = with(density) { 140.dp.toPx() }
    val draggingRight by remember { androidx.compose.runtime.derivedStateOf { offsetX.value >= 0f } }
    val revealed = swipeVisual(if (draggingRight) right else left, transaction)

    Box(modifier = Modifier.fillMaxWidth()) {
        // Revealed underneath as the row is dragged.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(revealed.color.copy(alpha = 0.16f))
                .padding(horizontal = 24.dp, vertical = 14.dp),
            contentAlignment = if (draggingRight) Alignment.CenterStart else Alignment.CenterEnd
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(revealed.icon, contentDescription = null, tint = revealed.color, modifier = Modifier.size(20.dp))
                Text(revealed.label, color = revealed.color, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { androidx.compose.ui.unit.IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                    state = androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                        val lowest = if (left != SwipeAction.NONE) -maxDragPx else 0f
                        val highest = if (right != SwipeAction.NONE) maxDragPx else 0f
                        val clamped = (offsetX.value + delta).coerceIn(lowest, highest)
                        scope.launch { offsetX.snapTo(clamped) }
                    },
                    onDragStopped = {
                        val x = offsetX.value
                        when {
                            x > triggerPx && right != SwipeAction.NONE -> onSwipeAction(right)
                            x < -triggerPx && left != SwipeAction.NONE -> onSwipeAction(left)
                        }
                        offsetX.animateTo(0f, animationSpec = androidx.compose.animation.core.tween(180))
                    }
                )
        ) {
            TransactionRow(transaction, remainingMinor, isPartiallyPaid, showCategory, onClick)
        }
    }
}

@Composable
private fun TransactionRow(
    transaction: Transaction,
    remainingMinor: Long,
    isPartiallyPaid: Boolean,
    showCategory: Boolean,
    onClick: () -> Unit
) {
    val isPositive = (transaction.type == TransactionType.RECEIVED && !transaction.isLoan) ||
        (transaction.type == TransactionType.SPENT && transaction.isLoan)
    val typeLabel = when {
        transaction.isLoan && transaction.type == TransactionType.SPENT -> "Loan given"
        transaction.isLoan && transaction.type == TransactionType.RECEIVED -> "Loan taken"
        transaction.isRepayment -> "Repayment"
        else -> null
    }
    val dimmed = transaction.settled
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        transaction.description,
                        fontWeight = FontWeight.Medium,
                        color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    if (transaction.pinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            modifier = Modifier.padding(start = 6.dp).size(13.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                        )
                    }
                    if (transaction.starred) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Starred",
                            modifier = Modifier.padding(start = 4.dp).size(13.dp),
                            tint = StarAmber
                        )
                    }
                    if (dimmed) {
                        Text("  •  Cleared", style = MaterialTheme.typography.labelSmall, color = GreenReceived)
                    } else if (isPartiallyPaid) {
                        Text("  •  Partially paid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                val dateText = transaction.date?.let { Date(it).toDisplayString() } ?: "No date"
                val category = if (showCategory) transaction.category else null
                val meta = listOfNotNull(dateText, typeLabel, category, if (transaction.archived) "Archived" else null).joinToString(" • ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isPartiallyPaid) {
                    Text(
                        "Remaining ${Money.format(remainingMinor)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = Money.formatSigned(transaction.amountMinor, transaction.type, transaction.isLoan),
                fontWeight = FontWeight.Bold,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
                        else if (isPositive) GreenReceived else RedSpent
            )
        }
    }
}

private fun buildShareText(state: AccountUiState, transactions: List<Transaction> = state.transactions): String {
    val sb = StringBuilder()
    sb.appendLine(state.accountName)
    sb.appendLine()
    sb.appendLine("Initial Balance: ${Money.format(state.initialBalance)}")
    sb.appendLine()
    if (transactions.size != state.transactions.size) {
        sb.appendLine("Selection: ${transactions.size} of ${state.transactions.size} transactions")
        sb.appendLine()
    }
    sb.appendLine("Transactions:")
    transactions.sortedBy { it.date ?: 0L }.forEach { txn ->
        val sign = if ((txn.type == TransactionType.RECEIVED && !txn.isLoan) || (txn.type == TransactionType.SPENT && txn.isLoan)) "+" else "-"
        val dateText = txn.date?.let { Date(it).toDisplayString() } ?: "No date"
        val typeSuffix = when {
            txn.isLoan && txn.type == TransactionType.SPENT -> if (txn.settled) " (Loan given, Paid)" else " (Loan given)"
            txn.isLoan && txn.type == TransactionType.RECEIVED -> if (txn.settled) " (Loan taken, Paid)" else " (Loan taken)"
            txn.isRepayment -> " (Repayment)"
            else -> ""
        }
        // Split-linked "Me" totals (see HisaabRepository.applySplit) are never edited in place, so
        // the line above always shows the original amount — this note is the only place the text
        // export reflects how much of it has actually been recovered elsewhere, matching what the
        // on-screen row already shows via its "Remaining ₹X" label. Additive only: it doesn't touch
        // the Loan suffix format above, which HisabTextImporter still depends on for round-tripping.
        val splitNote = state.splitTotalOverrides[txn.id]?.let { remaining ->
            when {
                remaining <= 0L -> " [fully recovered]"
                remaining < txn.amountMinor -> " [${Money.format(remaining)} still outstanding]"
                else -> ""
            }
        } ?: ""
        sb.appendLine("$dateText - ${txn.description}$typeSuffix$splitNote - $sign ${Money.format(txn.amountMinor, withSymbol = true)}")
    }
    sb.appendLine()
    sb.appendLine("Received Total: ${Money.format(state.received)}")
    sb.appendLine("Spent Total: ${Money.format(state.spent)}")
    if (state.hasLoans) {
        sb.appendLine("Loan Given Total: ${Money.format(state.loanGiven)}")
        sb.appendLine("Loan Taken Total: ${Money.format(state.loanTaken)}")
    }
    sb.appendLine("Current Balance: ${Money.format(state.balance)}")
    return sb.toString()
}


/** The share-format items, shared by the whole-account Share menu and the selection Share menu so they can never list different options. */
@Composable
private fun ShareMenuItems(
    showWhatsApp: Boolean,
    onChoose: (ShareKind) -> Unit
) {
    DropdownMenuItem(text = { Text("Share as Text") }, onClick = { onChoose(ShareKind.TEXT) })
    DropdownMenuItem(text = { Text("Share as Excel") }, onClick = { onChoose(ShareKind.EXCEL) })
    DropdownMenuItem(text = { Text("Share as JSON") }, onClick = { onChoose(ShareKind.JSON) })
    DropdownMenuItem(text = { Text("Share as PDF") }, onClick = { onChoose(ShareKind.PDF) })
    DropdownMenuItem(text = { Text("Share as Image") }, onClick = { onChoose(ShareKind.IMAGE) })
    if (showWhatsApp) DropdownMenuItem(text = { Text("Share via WhatsApp") }, onClick = { onChoose(ShareKind.WHATSAPP) })
}
