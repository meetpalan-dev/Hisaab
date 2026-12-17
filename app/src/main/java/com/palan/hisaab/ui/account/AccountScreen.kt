package com.palan.hisaab.ui.account

import com.palan.hisaab.ui.common.ThemedDropdownMenu
import com.palan.hisaab.ui.common.ThemedAlertDialog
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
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
import com.palan.hisaab.data.MessageApp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Description
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.FileDownload
import com.palan.hisaab.util.upiSourceLabel
import com.palan.hisaab.util.upiIdentifierOf
import com.palan.hisaab.ui.common.UpiSourceBadge
import com.palan.hisaab.ui.common.UpiAvatar
import com.palan.hisaab.util.BillPhotos
import com.palan.hisaab.util.BillDetails
import com.palan.hisaab.util.AiBillReader
import com.palan.hisaab.ui.common.CategoryBadge
import com.palan.hisaab.ui.common.MeAvatar
import com.palan.hisaab.ui.theme.SplitPayBack
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.lerp
import com.palan.hisaab.ui.common.TransactionLeadingIcon
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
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
private fun SwipeAction.appliesTo(cleared: Boolean, isRepayment: Boolean): Boolean = when (this) {
    SwipeAction.NONE -> false
    // A repayment is a settlement record, not something to settle or restore itself.
    SwipeAction.SETTLE -> !cleared && !isRepayment
    SwipeAction.RESTORE -> cleared && !isRepayment
    else -> true
}

private enum class ShareKind { TEXT, EXCEL, JSON, PDF, IMAGE }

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
    val isMeAccount = state.accountName.equals("Me", ignoreCase = true)
    // The UPI account is a statement history, not a ledger with a person: no balance, no Active/Cleared,
    // just the payments, filterable by which UPI app/number they came from, with an Import button.
    val isUpiAccount = state.accountName.equals(com.palan.hisaab.data.UPI_ACCOUNT_NAME, ignoreCase = true)
    var upiSourceFilter by remember { mutableStateOf<String?>(null) }
    var statementToImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickStatement = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) statementToImport = uri }
    // Non-null only when the optional AI bill reader is set up in Settings; the dialog then offers "Read with AI".
    val photoReader: (suspend (String) -> Result<BillDetails>)? =
        if (AiBillReader.isConfigured(settings)) { name -> AiBillReader.read(context, settings, name) } else null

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
                    snackbarHostState.showSnackbar("Split entries can't be deleted here. Open the split instead.")
                } else {
                    transactionPendingDelete = txn
                }
            }
        }
    }

    val tabTransactions = when (accountView) {
        AccountView.STARRED -> state.starredTransactions
        AccountView.ARCHIVED -> state.archivedTransactions
        AccountView.TABS -> if (isUpiAccount) {
            state.unarchivedTransactions.filter { upiSourceFilter == null || it.upiSource == upiSourceFilter }
        } else when (filter) {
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
        AccountView.TABS -> if (isUpiAccount) SwipeTab.ALL else when (filter) {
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

    fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share ${state.accountName} Hisab"))
    }

    /** Opens the SMS app on this account's number with [text] already filled in — the user only presses Send. */
    fun sendSms(text: String) {
        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = android.net.Uri.parse("smsto:${state.phoneNumber ?: ""}")
            putExtra("sms_body", text)
        }
        runCatching { context.startActivity(smsIntent) }
            .onFailure { coroutineScope.launch { snackbarHostState.showSnackbar("No SMS app found on this device") } }
    }

    /** Opens a WhatsApp chat with this account's number with [text] already filled in — the user only presses Send. */
    fun sendWhatsApp(text: String) {
        val number = whatsAppNumber(state.phoneNumber)
        if (number == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar("Add a valid phone number to this account to use WhatsApp") }
            return
        }
        val uri = android.net.Uri.parse("https://wa.me/$number").buildUpon().appendQueryParameter("text", text).build()
        // Try WhatsApp / WhatsApp Business directly first so no browser or chooser gets in the way.
        val opened = listOf("com.whatsapp", "com.whatsapp.w4b").any { pkg ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { setPackage(pkg) }) }.isSuccess
        }
        if (!opened) coroutineScope.launch { snackbarHostState.showSnackbar("WhatsApp isn't installed on this device") }
    }

    /** One entry point for every share format, for the whole account or a selection — [transactions] is whatever should be included. */
    fun runShare(kind: ShareKind, transactions: List<Transaction>) {
        val wholeAccount = transactions.size == state.transactions.size
        val scopedState = if (wholeAccount) state else state.copy(transactions = transactions)
        val title = "Share ${state.accountName} Hisab"
        when (kind) {
            ShareKind.TEXT -> shareText(buildShareText(state, transactions))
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
                    else if (isUpiAccount) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UpiAvatar(size = 32.dp)
                            Column(modifier = Modifier.padding(start = 10.dp)) {
                                Text("UPI", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                Text("Payment history", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    else if (isMeAccount) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.palan.hisaab.ui.common.AccountAvatar("Me", state.accountPhoto, size = 32.dp)
                            Column(modifier = Modifier.padding(start = 10.dp)) {
                                Text("Me", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                Text("Personal hisab", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (state.accountPhoto != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.palan.hisaab.ui.common.AccountAvatar(state.accountName, state.accountPhoto, size = 32.dp)
                            Text(state.accountName.ifBlank { "…" }, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                        }
                    } else Text(state.accountName.ifBlank { "…" }, fontWeight = FontWeight.SemiBold)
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
                    var showMessageMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = {
                                // The Message button always carries the pre-formatted summary; which app opens follows Settings (ask / SMS / WhatsApp).
                                when (settings.messageApp) {
                                    MessageApp.ASK -> showMessageMenu = true
                                    MessageApp.SMS -> sendSms(buildShareText(state, smsTransactions))
                                    MessageApp.WHATSAPP -> sendWhatsApp(buildShareText(state, smsTransactions))
                                }
                            },
                            enabled = !state.phoneNumber.isNullOrBlank() && (!selectionMode || selectedIds.isNotEmpty())
                        ) {
                            Icon(Icons.Filled.Sms, contentDescription = "Message this account via SMS or WhatsApp")
                        }
                        ThemedDropdownMenu(expanded = showMessageMenu, onDismissRequest = { showMessageMenu = false }) {
                            ThemedMenuItem("SMS", Icons.Filled.Sms) {
                                showMessageMenu = false
                                sendSms(buildShareText(state, smsTransactions))
                            }
                            ThemedMenuItem("WhatsApp", Icons.AutoMirrored.Filled.Chat) {
                                showMessageMenu = false
                                sendWhatsApp(buildShareText(state, smsTransactions))
                            }
                        }
                    }

                    if (selectionMode) {
                        val allVisibleSelected = visibleTransactions.isNotEmpty() && visibleTransactions.all { it.id in selectedIds }
                        TextButton(onClick = {
                            selectedIds = if (allVisibleSelected) emptySet() else visibleTransactions.map { it.id }.toSet()
                        }) { Text(if (allVisibleSelected) "Select none" else "Select all") }
                        IconButton(onClick = { showSelectionShareMenu = true }, enabled = selectedIds.isNotEmpty()) {
                            Icon(Icons.Filled.Share, contentDescription = "Share selected")
                        }
                        ThemedDropdownMenu(expanded = showSelectionShareMenu, onDismissRequest = { showSelectionShareMenu = false }) {
                            ShareMenuItems { kind ->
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
                        ThemedDropdownMenu(expanded = showShareMenu, onDismissRequest = { showShareMenu = false }) {
                            ShareMenuItems { kind ->
                                showShareMenu = false
                                runShare(kind, state.transactions)
                            }
                        }
                        IconButton(onClick = { showAccountMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        ThemedDropdownMenu(expanded = showAccountMenu, onDismissRequest = { showAccountMenu = false }) {
                            ThemedMenuItem(
                                if (accountView == AccountView.ARCHIVED) "Back to transactions" else "Archived transactions",
                                if (accountView == AccountView.ARCHIVED) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Archive
                            ) {
                                    showAccountMenu = false
                                    accountView = if (accountView == AccountView.ARCHIVED) AccountView.TABS else AccountView.ARCHIVED
                                }
                            if (isMeAccount) {
                                ThemedMenuItem("Initial balance", Icons.Filled.AccountBalanceWallet) { showAccountMenu = false; showInitialBalanceDialog = true }
                            }
                            ThemedMenuItem("Edit account", Icons.Filled.Edit) { showAccountMenu = false; showEditAccountDialog = true }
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
            if (isUpiAccount) {
                UpiHeader(state, upiSourceFilter)
            } else {
                BalanceHeader(
                    state = state,
                    onEditInitialBalance = { showInitialBalanceDialog = true }
                )
            }
            if (isMeAccount) MeMonthStrip(state)

            // One-tap reminder to the person on this account: the text is filled in, and you press Send yourself.
            if (!isMeAccount && !isUpiAccount && state.balance != 0L && !state.phoneNumber.isNullOrBlank()) {
                var showRemindMenu by remember { mutableStateOf(false) }
                val reminderText = "Hi ${state.accountName}, a quick reminder that ${Money.format(kotlin.math.abs(state.balance))} is still pending between us. Please let me know when you can settle it. Thanks!"
                Box(modifier = Modifier.padding(horizontal = Spacing.normal)) {
                    OutlinedButton(
                        onClick = {
                            when (settings.messageApp) {
                                MessageApp.ASK -> showRemindMenu = true
                                MessageApp.SMS -> sendSms(reminderText)
                                MessageApp.WHATSAPP -> sendWhatsApp(reminderText)
                            }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Send reminder")
                    }
                    ThemedDropdownMenu(expanded = showRemindMenu, onDismissRequest = { showRemindMenu = false }) {
                        ThemedMenuItem("SMS", Icons.Filled.Sms) { showRemindMenu = false; sendSms(reminderText) }
                        ThemedMenuItem("WhatsApp", Icons.AutoMirrored.Filled.Chat) { showRemindMenu = false; sendWhatsApp(reminderText) }
                    }
                }
            }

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
            } else if (isUpiAccount) {
                UpiSourceBar(
                    sources = state.transactions.mapNotNull { it.upiSource }.distinct().sorted(),
                    selected = upiSourceFilter,
                    onSelect = { upiSourceFilter = if (upiSourceFilter == it) null else it },
                    onImport = { pickStatement.launch(arrayOf("application/pdf")) }
                )
            } else if (state.transactions.isNotEmpty()) {
                // Same pattern as the Home screen's action row: two primary views side by side, and a
                // small icon toggle for the secondary "All" history view. Active / Cleared are strict
                // opposites; All is everything (Active + Cleared) and lights up when selected.
                val scheme = MaterialTheme.colorScheme
                val accentContainer = lerp(scheme.surface, scheme.primary, 0.26f)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(HistoryFilter.ACTIVE, HistoryFilter.CLEARED).forEach { f ->
                        if (filter == f) {
                            Button(
                                onClick = { filter = f },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accentContainer, contentColor = scheme.onSurface)
                            ) { Text(f.label, fontWeight = FontWeight.SemiBold) }
                        } else {
                            OutlinedButton(
                                onClick = { filter = f },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text(f.label) }
                        }
                    }
                    OutlinedIconToggleButton(
                        checked = filter == HistoryFilter.ALL,
                        onCheckedChange = { filter = if (it) HistoryFilter.ALL else HistoryFilter.ACTIVE },
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = IconButtonDefaults.outlinedIconToggleButtonColors(
                            checkedContainerColor = accentContainer,
                            checkedContentColor = scheme.primary
                        )
                    ) {
                        Icon(Icons.Filled.History, contentDescription = "All transactions")
                    }
                }
            }

            if (visibleTransactions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (accountView == AccountView.STARRED) "No starred transactions yet.\nStar one from its Edit screen or with a swipe."
                        else if (accountView == AccountView.ARCHIVED) "No archived transactions."
                        else if (state.transactions.isEmpty())
                            if (isMeAccount) "Nothing logged yet.\nTap + to record what you spent or received." else "No transactions yet.\nTap + to add Received or Spent."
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
                                val monthIds = txnsInMonth.map { it.id }
                                val picked = monthIds.count { it in selectedIds }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        // While selecting, tapping a heading toggles everything under it.
                                        .then(
                                            if (selectionMode) Modifier.clickable {
                                                selectedIds = if (picked == monthIds.size) selectedIds - monthIds.toSet() else selectedIds + monthIds
                                            } else Modifier
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selectionMode) {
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
                                        cleared = state.isCleared(txn),
                                        payBack = txn.id in state.splitPayBackIds,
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
                                        onLongClick = {
                                            // Long-press starts multi-select, like long-pressing an account on Home.
                                            if (!selectionMode) {
                                                selectionMode = true
                                                selectedIds = setOf(txn.id)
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
        ThemedAlertDialog(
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
            photoReader = photoReader,
            onSave = { type, amountMinor, description, date, category, isLoan, photoPath, starred, pinned ->
                viewModel.addTransaction(type, amountMinor, description, date, category, isLoan, photoPath, starred, pinned) { newId ->
                    // A photo saved without details is read in the background if the AI reader is set up.
                    if (photoPath != null && amountMinor == 0L) AiBillReader.autoFill(context, repository, settings, newId)
                }
                showAddDialog = false
            }
        )
    }

    editingTransaction?.let { txn ->
        AddEditTransactionDialog(
            existing = txn,
            autoFillTodayDate = settings.autoFillTodayDate,
            onDismiss = { editingTransaction = null },
            photoReader = photoReader,
            onSave = { type, amountMinor, description, date, category, isLoan, photoPath, _, _ ->
                val latest = state.transactions.firstOrNull { it.id == txn.id } ?: txn
                // Saving counts as reviewing, so any "check details" flag from the AI reader clears.
                viewModel.updateTransaction(
                    latest.copy(
                        type = type, amountMinor = amountMinor, description = description, date = date,
                        category = category, isLoan = isLoan, photoPath = photoPath, needsReview = false
                    )
                )
                if (latest.photoPath != null && latest.photoPath != photoPath) BillPhotos.delete(context, latest.photoPath)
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
        ThemedAlertDialog(
            onDismissRequest = { repaymentResult = null },
            title = { Text("Hisaab settled") },
            text = {
                Column {
                    Text("${Money.format(result.totalAllocatedMinor)} applied against outstanding hisaab")
                    result.cleared.forEach { Text("✓ ${it.description}: fully cleared") }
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
        ThemedAlertDialog(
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

    statementToImport?.let { uri ->
        com.palan.hisaab.ui.importstatement.GpayImportHost(
            uri = uri,
            repository = repository,
            onClose = { statementToImport = null },
            onOpenAccount = { statementToImport = null }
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
            currentPhoto = state.accountPhoto,
            onDismiss = { showEditAccountDialog = false },
            onSave = { name, phone, photo ->
                viewModel.updateDetails(name, phone)
                if (photo != state.accountPhoto) {
                    viewModel.setPhoto(photo)
                    com.palan.hisaab.util.AccountPhotos.delete(context, state.accountPhoto)
                }
                showEditAccountDialog = false
            },
            onDeleteAccount = {
                showEditAccountDialog = false
                showDeleteAccountConfirm = true
            }
        )
    }

    if (showDeleteAccountConfirm) {
        ThemedAlertDialog(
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
                // An opening balance is only shown when there is one (Me can set it from the ⋮ menu).
                if (state.initialBalance != 0L) {
                    StatColumn(
                        label = "Initial Balance",
                        value = Money.format(state.initialBalance),
                        modifier = Modifier.clickable { onEditInitialBalance() }
                    )
                }
                StatColumn(label = "Received", value = Money.format(state.received), valueColor = GreenReceived, leadingIcon = Icons.Filled.ArrowDownward)
                StatColumn(label = "Spent", value = Money.format(state.spent), valueColor = RedSpent, leadingIcon = Icons.Filled.ArrowUpward)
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

/**
 * The UPI account's header: what came in and went out (for the selected app/number, or all), and
 * which source is showing. No current/initial balance — for a payment history it means nothing.
 */
@Composable
private fun UpiHeader(state: AccountUiState, sourceFilter: String?) {
    val shown = state.unarchivedTransactions.filter { sourceFilter == null || it.upiSource == sourceFilter }
    val received = shown.filter { it.type == TransactionType.RECEIVED }.sumOf { it.amountMinor }
    val spent = shown.filter { it.type == TransactionType.SPENT }.sumOf { it.amountMinor }
    val sources = state.transactions.mapNotNull { it.upiSource }.distinct()
    Card(
        modifier = Modifier.fillMaxWidth().padding(Spacing.normal),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sourceFilter != null) UpiSourceBadge(sourceFilter, size = 28.dp) else UpiAvatar(size = 28.dp)
                Text(
                    when {
                        sourceFilter != null -> upiSourceLabel(sourceFilter)
                        sources.size > 1 -> "All UPI sources"
                        sources.size == 1 -> upiSourceLabel(sources.first())
                        else -> "No statements imported yet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatColumn(label = "Received", value = Money.format(received), valueColor = GreenReceived, leadingIcon = Icons.Filled.ArrowDownward)
                StatColumn(label = "Spent", value = Money.format(spent), valueColor = RedSpent, leadingIcon = Icons.Filled.ArrowUpward)
                StatColumn(label = "Payments", value = shown.size.toString())
            }
        }
    }
}

/**
 * Replaces Active / Cleared on the UPI account: one round icon per imported UPI app + number
 * (tap to show just that one, tap again for all) and an Import button for adding a statement.
 */
@Composable
private fun UpiSourceBar(sources: List<String>, selected: String?, onSelect: (String) -> Unit, onImport: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accentContainer = lerp(scheme.surface, scheme.primary, 0.26f)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sources.forEach { key ->
                val isSelected = selected == key
                val id = upiIdentifierOf(key)
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) accentContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .border(1.dp, if (isSelected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(14.dp))
                        .clickable { onSelect(key) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UpiSourceBadge(key, size = 28.dp)
                    if (id.isNotBlank()) {
                        Text("…${id.takeLast(4)}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onImport,
            modifier = Modifier.height(44.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Import")
        }
    }
}

@Composable
private fun StatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    leadingIcon: ImageVector? = null
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = valueColor, modifier = Modifier.size(14.dp))
                androidx.compose.foundation.layout.Spacer(Modifier.width(2.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

/**
 * The Me account's at-a-glance month: what came in, what went out (a split I paid counts at what
 * it really costs me, not the full amount fronted) and the net. Loans and repayments are left out
 * — they're money moving, not personal income or spending. Display-only; balances are untouched.
 */
@Composable
private fun MeMonthStrip(state: AccountUiState) {
    val (received, spent) = remember(state.transactions, state.splitEffectiveCosts) {
        val now = java.util.Calendar.getInstance()
        var rec = 0L
        var sp = 0L
        state.transactions.forEach { t ->
            val date = t.date ?: return@forEach
            if (t.isRepayment || t.isLoan) return@forEach
            val c = java.util.Calendar.getInstance().apply { timeInMillis = date }
            if (c.get(java.util.Calendar.YEAR) != now.get(java.util.Calendar.YEAR) ||
                c.get(java.util.Calendar.MONTH) != now.get(java.util.Calendar.MONTH)) return@forEach
            when (t.type) {
                TransactionType.RECEIVED -> rec += t.amountMinor
                TransactionType.SPENT -> sp += state.splitEffectiveCosts[t.id] ?: t.amountMinor
                else -> Unit
            }
        }
        rec to sp
    }
    val net = received - spent
    val monthLabel = remember { java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date()) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(monthLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatColumn(label = "Received", value = Money.format(received), valueColor = GreenReceived, leadingIcon = Icons.Filled.ArrowDownward)
                StatColumn(label = "Spent", value = Money.format(spent), valueColor = RedSpent, leadingIcon = Icons.Filled.ArrowUpward)
                StatColumn(
                    label = "Net",
                    value = Money.format(net),
                    valueColor = if (net < 0) RedSpent else if (net > 0) GreenReceived else MaterialTheme.colorScheme.onSurface
                )
            }
        }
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
    cleared: Boolean,
    payBack: Boolean,
    showCategory: Boolean,
    leftToRight: SwipeAction,
    rightToLeft: SwipeAction,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeAction: (SwipeAction) -> Unit
) {
    // A Me-paid split whose other shares are all in counts as cleared too, even though it isn't flagged settled.
    val right = if (leftToRight.appliesTo(cleared, transaction.isRepayment)) leftToRight else SwipeAction.NONE
    val left = if (rightToLeft.appliesTo(cleared, transaction.isRepayment)) rightToLeft else SwipeAction.NONE
    if (right == SwipeAction.NONE && left == SwipeAction.NONE) {
        TransactionRow(transaction, remainingMinor, isPartiallyPaid, cleared, payBack, showCategory, onClick, onLongClick)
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
            TransactionRow(transaction, remainingMinor, isPartiallyPaid, cleared, payBack, showCategory, onClick, onLongClick)
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun TransactionRow(
    transaction: Transaction,
    remainingMinor: Long,
    isPartiallyPaid: Boolean,
    cleared: Boolean,
    payBack: Boolean,
    showCategory: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isPositive = (transaction.type == TransactionType.RECEIVED && !transaction.isLoan) ||
        (transaction.type == TransactionType.SPENT && transaction.isLoan)
    val typeLabel = when {
        transaction.isLoan && transaction.type == TransactionType.SPENT -> "Loan given"
        transaction.isLoan && transaction.type == TransactionType.RECEIVED -> "Loan taken"
        transaction.isRepayment -> "Repayment"
        payBack -> "Split pay-back"
        else -> null
    }
    val dimmed = cleared
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (payBack) {
                androidx.compose.foundation.layout.Box(modifier = Modifier.alpha(if (dimmed) 0.5f else 1f)) {
                    CategoryBadge(Icons.AutoMirrored.Filled.CallSplit, SplitPayBack)
                }
            } else {
                TransactionLeadingIcon(transaction, showCategory = showCategory, dimmed = dimmed)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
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
                    if (transaction.photoPath != null) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = "Has a bill photo",
                            modifier = Modifier.padding(start = 4.dp).size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                val meta = listOfNotNull(dateText, typeLabel, category, if (transaction.archived) "Archived" else null, if (transaction.needsReview) "Check details" else null).joinToString(" • ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isPartiallyPaid) {
                    Text(
                        "Remaining ${Money.format(remainingMinor)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (transaction.amountMinor == 0L && transaction.photoPath != null) {
                // Photo saved first, details to come (by hand or the AI reader).
                Text("Details pending", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            } else Text(
                // A split I owe back to the payer reads as owed (-), in its own colour — I never received that money.
                text = if (payBack) "- ${Money.format(transaction.amountMinor)}"
                    else Money.formatSigned(transaction.amountMinor, transaction.type, transaction.isLoan),
                fontWeight = FontWeight.Bold,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
                        else if (payBack) SplitPayBack
                        else if (isPositive) GreenReceived else RedSpent
            )
        }
    }
}

private fun buildShareText(state: AccountUiState, transactions: List<Transaction> = state.transactions): String {
    val sb = StringBuilder()
    sb.appendLine(state.accountName)
    sb.appendLine()
    if (state.initialBalance != 0L) sb.appendLine("Initial Balance: ${Money.format(state.initialBalance)}")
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
    onChoose: (ShareKind) -> Unit
) {
    Text(
        "Share as",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
    ThemedMenuItem("Text", Icons.Filled.Description) { onChoose(ShareKind.TEXT) }
    ThemedMenuItem("Excel", Icons.Filled.TableChart) { onChoose(ShareKind.EXCEL) }
    ThemedMenuItem("JSON", Icons.Filled.DataObject) { onChoose(ShareKind.JSON) }
    ThemedMenuItem("PDF", Icons.Filled.PictureAsPdf) { onChoose(ShareKind.PDF) }
    ThemedMenuItem("Image", Icons.Filled.Image) { onChoose(ShareKind.IMAGE) }
}

/** A menu row with an icon in the app's accent colour. */
@Composable
private fun ThemedMenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        onClick = onClick
    )
}

/**
 * Turns a saved phone number into the digits-only international form WhatsApp's wa.me links need.
 * A bare 10-digit number (or one with a leading 0) is assumed to be Indian and gets 91 in front;
 * anything already carrying a country code (+91…, 0091…, 91…) is kept as typed. Null if it doesn't
 * look like a usable number.
 */
internal fun whatsAppNumber(raw: String?): String? {
    var digits = raw.orEmpty().filter { it.isDigit() }
    if (digits.startsWith("00")) digits = digits.drop(2)
    if (digits.length == 11 && digits.startsWith("0")) digits = digits.drop(1)
    if (digits.length == 10) digits = "91$digits"
    return digits.takeIf { it.length in 11..15 }
}
