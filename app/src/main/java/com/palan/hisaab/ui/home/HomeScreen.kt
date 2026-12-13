package com.palan.hisaab.ui.home

import com.palan.hisaab.ui.common.ThemedDropdownMenu
import com.palan.hisaab.ui.common.ThemedAlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.palan.hisaab.data.AccountSummary
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.SettingsRepository
import com.palan.hisaab.data.dao.TransactionWithAccount
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.split.SplitHistoryCard
import com.palan.hisaab.ui.common.MeAvatar
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Edit
import com.palan.hisaab.ui.common.SwipeReveal
import com.palan.hisaab.ui.common.SwipeRevealRow
import com.palan.hisaab.ui.common.TransactionLeadingIcon
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import com.palan.hisaab.util.toDisplayString
import java.util.Date
import com.palan.hisaab.ui.common.InitialsAvatar
import com.palan.hisaab.ui.common.rememberDataTransfer
import com.palan.hisaab.ui.createaccount.CreateAccountDialog
import com.palan.hisaab.ui.theme.Spacing
import com.palan.hisaab.util.Money
import com.palan.hisaab.viewmodel.HomeViewModel
import com.palan.hisaab.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    repository: HisaabRepository,
    settingsRepository: SettingsRepository,
    onOpenAccount: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSplit: () -> Unit,
    onOpenSplitDetails: (Long) -> Unit
) {
    val factory = remember {
        viewModelFactory { initializer { HomeViewModel(repository) } }
    }
    val viewModel: HomeViewModel = viewModel(factory = factory)
    val settingsFactory = remember {
        viewModelFactory { initializer { SettingsViewModel(settingsRepository) } }
    }
    val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
    val settings by settingsViewModel.settings.collectAsState()

    val allSummaries by viewModel.accountSummaries.collectAsState()
    val visibleSummaries = if (settings.hideZeroBalanceAccounts) allSummaries.filter { it.balance != 0L } else allSummaries
    // "Me" first (when that setting is on), then pinned accounts, then everyone else in the
    // existing (alphabetical) order — sortedWith is stable, so the rest keeps its order.
    val summaries = visibleSummaries.sortedWith(
        compareByDescending<AccountSummary> { settings.pinMeToTop && it.account.name.equals("Me", ignoreCase = true) }
            .thenByDescending { it.account.pinned }
    )
    val historyMode by viewModel.historyMode.collectAsState()
    val historyShowsSplits by viewModel.historyShowsSplits.collectAsState()
    val query by viewModel.query.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var showNewTransaction by remember { mutableStateOf(false) }
    // History-list row actions (swipe): the row being edited / awaiting delete confirmation.
    var editingHistoryTxn by remember { mutableStateOf<com.palan.hisaab.data.entity.Transaction?>(null) }
    var deletingHistoryTxn by remember { mutableStateOf<com.palan.hisaab.data.entity.Transaction?>(null) }
    var editingSplit by remember { mutableStateOf<com.palan.hisaab.data.SplitStatusSummary?>(null) }
    var deletingSplit by remember { mutableStateOf<com.palan.hisaab.data.SplitStatusSummary?>(null) }
    val historyContext = androidx.compose.ui.platform.LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }

    fun exitSelectionMode() {
        selectionMode = false
        selectedIds = emptySet()
    }

    // Everything selected except "Me", which can never be deleted.
    val deletableIds = summaries
        .filter { it.account.id in selectedIds && !it.account.name.equals("Me", ignoreCase = true) }
        .map { it.account.id }
        .toSet()

    /** Shares the selected accounts: as readable text, or as an importable JSON file (opens in Hisaab via Import). */
    val shareScope = androidx.compose.runtime.rememberCoroutineScope()
    val shareContext = androidx.compose.ui.platform.LocalContext.current
    fun shareSelectedAccounts(asJson: Boolean) {
        val ids = selectedIds
        shareScope.launch {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            if (asJson) {
                val json = repository.exportAccountsToJson(ids)
                val file = java.io.File(java.io.File(shareContext.cacheDir, "shared").apply { mkdirs() }, "hisaab_accounts.json")
                file.writeText(json)
                val uri = androidx.core.content.FileProvider.getUriForFile(shareContext, "com.palan.hisaab.fileprovider", file)
                send.type = "application/json"
                send.putExtra(android.content.Intent.EXTRA_STREAM, uri)
                send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                send.type = "text/plain"
                send.putExtra(android.content.Intent.EXTRA_TEXT, repository.buildAccountsText(ids))
            }
            shareContext.startActivity(android.content.Intent.createChooser(send, "Share accounts"))
        }
    }

    BackHandler(enabled = historyMode) { viewModel.toggleHistoryMode() }

    // Tidy the private bills folder once per visit: photos whose transaction (or account) was deleted, or that were replaced.
    val sweepContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.palan.hisaab.util.BillPhotos.sweepOrphans(sweepContext, repository.getAllPhotoPaths().toSet())
            com.palan.hisaab.util.AccountPhotos.sweepOrphans(sweepContext, repository.getAllAccountPhotoPaths().toSet())
        }
    }

    val transfer = rememberDataTransfer(repository, onOpenAccount)

    // History mode is tinted from the live colour scheme (primary over background/surface) rather
    // than fixed colours, so it follows Light/Dark, every accent and Material You wallpaper colours.
    val scheme = MaterialTheme.colorScheme
    val screenBackground by animateColorAsState(
        if (historyMode) lerp(scheme.background, scheme.primary, 0.08f) else scheme.background,
        label = "homeBackground"
    )
    val accentContainer = lerp(scheme.surface, scheme.primary, 0.26f)

    Scaffold(
        containerColor = screenBackground,
        topBar = {
            TopAppBar(
                title = {
                    if (selectionMode) {
                        Text("${selectedIds.size} selected", fontWeight = FontWeight.Bold)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("हिसाब", fontWeight = FontWeight.Bold)
                            if (historyMode) {
                                Surface(
                                    modifier = Modifier.padding(start = 10.dp),
                                    shape = RoundedCornerShape(50),
                                    color = accentContainer
                                ) {
                                    Text(
                                        "History",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = screenBackground),
                navigationIcon = {
                    if (selectionMode) {
                        IconButton(onClick = { exitSelectionMode() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                        }
                    }
                },
                actions = {
                    if (selectionMode) {
                        // "Me" can be shared with the rest, but it can't be deleted and is pinned by its own setting, so pin/delete skip it.
                        val actionable = summaries.filter { it.account.id in selectedIds && !it.account.name.equals("Me", ignoreCase = true) }
                        val allSelectedPinned = actionable.isNotEmpty() && actionable.all { it.account.pinned }
                        val allSelected = summaries.isNotEmpty() && summaries.all { it.account.id in selectedIds }
                        IconButton(onClick = {
                            selectedIds = if (allSelected) emptySet() else summaries.map { it.account.id }.toSet()
                        }) {
                            Icon(Icons.Filled.SelectAll, contentDescription = if (allSelected) "Select none" else "Select all")
                        }
                        Box {
                            IconButton(onClick = { showShareMenu = true }, enabled = selectedIds.isNotEmpty()) {
                                Icon(Icons.Filled.Share, contentDescription = "Share selected")
                            }
                            ThemedDropdownMenu(expanded = showShareMenu, onDismissRequest = { showShareMenu = false }) {
                                Text(
                                    "Share as",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                                DropdownMenuItem(
                                    text = { Text("Text") },
                                    leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { showShareMenu = false; shareSelectedAccounts(asJson = false) }
                                )
                                DropdownMenuItem(
                                    text = { Text("JSON") },
                                    leadingIcon = { Icon(Icons.Filled.DataObject, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { showShareMenu = false; shareSelectedAccounts(asJson = true) }
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.setAccountsPinned(actionable.map { it.account.id }.toSet(), !allSelectedPinned) { exitSelectionMode() } },
                            enabled = actionable.isNotEmpty()
                        ) {
                            Icon(
                                if (allSelectedPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (allSelectedPinned) "Unpin selected" else "Pin selected"
                            )
                        }
                        IconButton(onClick = { showDeleteConfirm = true }, enabled = deletableIds.isNotEmpty()) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
                        }
                    } else {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        ThemedDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (!historyMode) {
                                DropdownMenuItem(
                                    text = { Text("New Account") },
                                    leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = { showMenu = false; showCreateDialog = true }
                                )
                            }
                            // One Import for everything — the app works out from the file itself what it is.
                            DropdownMenuItem(
                                text = { Text("Import") },
                                leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { showMenu = false; transfer.importAny() }
                            )
                            DropdownMenuItem(
                                text = { Text("Export Backup") },
                                leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { showMenu = false; transfer.exportBackup() }
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal, vertical = Spacing.tight),
                placeholder = { Text(if (historyMode) "Search transactions or splits..." else "Search accounts or people") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                )
            )

            if (!selectionMode) {
                val buttonTextStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
                val tight = PaddingValues(horizontal = 8.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.normal),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!historyMode) {
                        Button(
                            onClick = onOpenSplit,
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = tight
                        ) {
                            Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                            Text("Split Expense", style = buttonTextStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showNewTransaction = true },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = tight
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                            Text("New Transaction", style = buttonTextStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        // The two creation buttons become view switchers: the active view is filled
                        // with the accent container, the inactive one is outlined.
                        HistoryTabButton(
                            label = "Split Transaction",
                            active = historyShowsSplits,
                            accentContainer = accentContainer,
                            textStyle = buttonTextStyle,
                            contentPadding = tight,
                            modifier = Modifier.weight(1f).height(52.dp),
                            onClick = { viewModel.setHistoryShowsSplits(true) }
                        )
                        HistoryTabButton(
                            label = "Singular Transaction",
                            active = !historyShowsSplits,
                            accentContainer = accentContainer,
                            textStyle = buttonTextStyle,
                            contentPadding = tight,
                            modifier = Modifier.weight(1f).height(52.dp),
                            onClick = { viewModel.setHistoryShowsSplits(false) }
                        )
                    }
                    OutlinedIconToggleButton(
                        checked = historyMode,
                        onCheckedChange = {
                            exitSelectionMode()
                            viewModel.toggleHistoryMode()
                        },
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = IconButtonDefaults.outlinedIconToggleButtonColors(
                            checkedContainerColor = accentContainer,
                            checkedContentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = if (historyMode) "Back to accounts" else "Transaction history"
                        )
                    }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 4.dp))
            }

            if (historyMode) {
                val swipesOn = settings.swipeToSettleEnabled
                if (historyShowsSplits) {
                    SplitHistoryList(
                        viewModel = viewModel,
                        searching = query.isNotBlank(),
                        swipe = settings.historySwipeSplit,
                        swipesOn = swipesOn,
                        onOpenSplitDetails = onOpenSplitDetails,
                        onEdit = { editingSplit = it },
                        onDelete = { deletingSplit = it },
                        onShare = { shareSplitSummary(historyContext, it) }
                    )
                } else {
                    SingularHistoryList(
                        viewModel = viewModel,
                        searching = query.isNotBlank(),
                        showCategory = settings.showCategories,
                        swipe = settings.historySwipeSingular,
                        swipesOn = swipesOn,
                        onOpenAccount = onOpenAccount,
                        onEdit = { editingHistoryTxn = it },
                        onDelete = { deletingHistoryTxn = it },
                        onStar = { viewModel.setStarred(it, !it.starred) }
                    )
                }
            } else if (summaries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No accounts yet.\nTap New Transaction or Split Expense above to start.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = Spacing.normal, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.tight)
                ) {
                    items(summaries, key = { it.account.id }) { summary ->
                        val isMe = summary.account.name.equals("Me", ignoreCase = true)
                        AccountCard(
                            summary = summary,
                            selectionMode = selectionMode,
                            selected = summary.account.id in selectedIds,
                            protectedFromDeletion = isMe,
                            showPinned = summary.account.pinned || (isMe && settings.pinMeToTop),
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (summary.account.id in selectedIds) selectedIds - summary.account.id
                                        else selectedIds + summary.account.id
                                } else {
                                    onOpenAccount(summary.account.id)
                                }
                            },
                            onLongClick = {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedIds = setOf(summary.account.id)
                                }
                            }
                        )
                    }
                    item { androidx.compose.foundation.layout.Spacer(Modifier.padding(40.dp)) }
                }
            }
        }
    }

    editingHistoryTxn?.let { txn ->
        com.palan.hisaab.ui.addtransaction.AddEditTransactionDialog(
            existing = txn,
            autoFillTodayDate = settings.autoFillTodayDate,
            onDismiss = { editingHistoryTxn = null },
            photoReader = if (com.palan.hisaab.util.AiBillReader.isConfigured(settings)) {
                { name -> com.palan.hisaab.util.AiBillReader.read(historyContext, settings, name) }
            } else null,
            onSave = { type, amountMinor, description, date, category, isLoan, photoPath, _, _ ->
                // Saving counts as reviewing, so any "check details" flag from the AI reader clears.
                viewModel.updateTransaction(
                    txn.copy(
                        type = type, amountMinor = amountMinor, description = description, date = date,
                        category = category, isLoan = isLoan, photoPath = photoPath, needsReview = false
                    )
                )
                if (txn.photoPath != null && txn.photoPath != photoPath) com.palan.hisaab.util.BillPhotos.delete(historyContext, txn.photoPath)
                editingHistoryTxn = null
            },
            onDelete = {
                deletingHistoryTxn = txn
                editingHistoryTxn = null
            },
            onToggleStar = { viewModel.setStarred(txn, !txn.starred); editingHistoryTxn = null },
            onTogglePin = { viewModel.setPinned(txn, !txn.pinned); editingHistoryTxn = null },
            onToggleArchive = { viewModel.setArchived(txn, !txn.archived); editingHistoryTxn = null }
        )
    }

    deletingHistoryTxn?.let { txn ->
        ThemedAlertDialog(
            onDismissRequest = { deletingHistoryTxn = null },
            title = { Text("Delete this transaction?") },
            text = { Text("\"${txn.description}\" (${Money.format(txn.amountMinor)}) will be removed and balances recalculated. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTransaction(txn)
                    deletingHistoryTxn = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingHistoryTxn = null }) { Text("Cancel") } }
        )
    }

    editingSplit?.let { split ->
        var text by remember(split.record.id) { mutableStateOf(split.record.description) }
        ThemedAlertDialog(
            onDismissRequest = { editingSplit = null },
            title = { Text("Edit split") },
            text = {
                Column {
                    OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = {
                        val id = split.record.id
                        editingSplit = null
                        onOpenSplitDetails(id)
                    }) { Text("Open full details") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) viewModel.renameSplit(split.record.id, text.trim())
                    editingSplit = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSplit = null }) { Text("Cancel") } }
        )
    }

    deletingSplit?.let { split ->
        ThemedAlertDialog(
            onDismissRequest = { deletingSplit = null },
            title = { Text("Delete this split?") },
            text = {
                Text(
                    "\"${split.record.description}\" and everything it created (the payer's total, each person's share, and repayments made only for those shares) will be deleted. Balances are recalculated. This can't be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSplit(split.record.id)
                    deletingSplit = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingSplit = null }) { Text("Cancel") } }
        )
    }

    if (showNewTransaction) {
        val homeContext = androidx.compose.ui.platform.LocalContext.current
        val accounts by viewModel.allAccounts.collectAsState()
        var accountQuery by remember { mutableStateOf("") }
        var selectedAccountId by remember { mutableStateOf<Long?>(null) }
        var pickedPhone by remember { mutableStateOf<String?>(null) }
        var pickedPhoto by remember { mutableStateOf<String?>(null) }
        // A contact fills the account box: an existing account of that name/number is chosen,
        // otherwise it becomes the new account's name and number.
        val pickContact = com.palan.hisaab.ui.common.rememberContactPicker { contact ->
            val digits = contact.phone.filter { it.isDigit() }.takeLast(10)
            val match = accounts.firstOrNull { it.name.equals(contact.name, ignoreCase = true) }
                ?: accounts.firstOrNull { digits.length >= 7 && it.phoneNumber?.filter { c -> c.isDigit() }?.takeLast(10) == digits }
            accountQuery = match?.name ?: contact.name
            selectedAccountId = match?.id
            pickedPhone = if (match == null) contact.phone.ifBlank { null } else null
            // A contact's photo goes onto the account only if it is created new here.
            pickedPhoto = if (match == null) contact.photoName else null
        }
        com.palan.hisaab.ui.addtransaction.AddEditTransactionDialog(
            existing = null,
            autoFillTodayDate = settings.autoFillTodayDate,
            onDismiss = { showNewTransaction = false },
            accountSection = {
                com.palan.hisaab.ui.home.AccountPickerSection(
                    accounts = accounts,
                    query = accountQuery,
                    selectedId = selectedAccountId,
                    onQueryChange = { text ->
                        accountQuery = text
                        // Editing the text un-selects, unless it still names the chosen account.
                        if (accounts.firstOrNull { it.id == selectedAccountId }?.name != text) selectedAccountId = null
                        pickedPhone = null
                        pickedPhoto = null
                    },
                    onSelect = { account ->
                        accountQuery = account.name
                        selectedAccountId = account.id
                        pickedPhone = null
                        pickedPhoto = null
                    },
                    onPickContact = pickContact
                )
            },
            saveEnabled = accountQuery.isNotBlank(),
            photoReader = if (com.palan.hisaab.util.AiBillReader.isConfigured(settings)) {
                { name -> com.palan.hisaab.util.AiBillReader.read(homeContext, settings, name) }
            } else null,
            onSave = { type, amountMinor, description, date, category, isLoan, photoPath, starred, pinned ->
                viewModel.addTransaction(
                    accountName = accountQuery,
                    existingAccountId = selectedAccountId,
                    phone = pickedPhone,
                    newAccountPhoto = pickedPhoto,
                    type = type,
                    amountMinor = amountMinor,
                    description = description,
                    date = date,
                    category = category,
                    isLoan = isLoan,
                    photoPath = photoPath,
                    starred = starred,
                    pinned = pinned
                ) { accountId, transactionId ->
                    if (photoPath != null && amountMinor == 0L) {
                        com.palan.hisaab.util.AiBillReader.autoFill(homeContext, repository, settings, transactionId)
                    }
                    showNewTransaction = false
                    onOpenAccount(accountId)
                }
            }
        )
    }

    if (showCreateDialog) {
        CreateAccountDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, startingBalance, phoneNumber, photoPath ->
                viewModel.createAccount(name, startingBalance, phoneNumber, photoPath) { newId ->
                    showCreateDialog = false
                    onOpenAccount(newId)
                }
            }
        )
    }

    transfer.dialogs()

    if (showDeleteConfirm) {
        val toDelete = summaries.filter { it.account.id in deletableIds }
        ThemedAlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${deletableIds.size} account${if (deletableIds.size == 1) "" else "s"}?") },
            text = {
                Column {
                    Text("This permanently deletes all transaction history for:")
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
                    toDelete.forEach { s -> Text("• ${s.account.name} (${Money.format(s.balance)})", style = MaterialTheme.typography.bodySmall) }
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
                    Text("This can't be undone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAccounts(deletableIds) {
                        showDeleteConfirm = false
                        exitSelectionMode()
                    }
                }) { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@ExperimentalFoundationApi
@Composable
private fun AccountCard(
    summary: AccountSummary,
    selectionMode: Boolean,
    selected: Boolean,
    protectedFromDeletion: Boolean,
    showPinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isUpi = summary.account.name.equals(com.palan.hisaab.data.UPI_ACCOUNT_NAME, ignoreCase = true)
    // A payment history has no meaningful balance, so the UPI card shows none.
    val isNegative = summary.balance < 0 && !isUpi
    Card(
        modifier = Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
                androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
            }
            com.palan.hisaab.ui.common.AccountAvatar(summary.account.name, summary.account.photoPath)
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = summary.account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (showPinned) {
                        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        )
                    }
                    if (selectionMode && protectedFromDeletion) {
                        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                        Text(
                            "Can't delete",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isUpi) {
                    Text(
                        "Payment history",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (isNegative) {
                    Text(
                        "You owe",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!isUpi) {
                Text(
                    text = Money.format(summary.balance),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** A view-switcher button for History mode: filled with the accent container when [active], outlined otherwise. */
@Composable
private fun HistoryTabButton(
    label: String,
    active: Boolean,
    accentContainer: Color,
    textStyle: androidx.compose.ui.text.TextStyle,
    contentPadding: PaddingValues,
    modifier: Modifier,
    onClick: () -> Unit
) {
    if (active) {
        Button(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(14.dp),
            contentPadding = contentPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = accentContainer,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) { Text(label, style = textStyle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(14.dp),
            contentPadding = contentPadding
        ) { Text(label, style = textStyle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** History mode, "Split Transaction" tab: every split, newest first. Tap a card to open (and edit) it; the card's share icon sends its summary. */
@Composable
private fun SplitHistoryList(
    viewModel: HomeViewModel,
    searching: Boolean,
    swipe: com.palan.hisaab.data.HistorySwipeConfig,
    swipesOn: Boolean,
    onOpenSplitDetails: (Long) -> Unit,
    onEdit: (com.palan.hisaab.data.SplitStatusSummary) -> Unit,
    onDelete: (com.palan.hisaab.data.SplitStatusSummary) -> Unit,
    onShare: (com.palan.hisaab.data.SplitStatusSummary) -> Unit
) {
    val splits by viewModel.splitHistory.collectAsState()
    if (splits.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (searching) "No matching splits." else "No splits yet.\nExpenses you split will show up here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = Spacing.normal, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight)
    ) {
        items(splits, key = { it.record.id }) { split ->
            SwipeRevealRow(
                leftToRight = if (swipesOn) historyReveal(swipe.leftToRight, forSplits = true, starred = false) else null,
                rightToLeft = if (swipesOn) historyReveal(swipe.rightToLeft, forSplits = true, starred = false) else null,
                onTrigger = { ltr ->
                    when (if (ltr) swipe.leftToRight else swipe.rightToLeft) {
                        com.palan.hisaab.data.HistorySwipeAction.EDIT -> onEdit(split)
                        com.palan.hisaab.data.HistorySwipeAction.DELETE -> onDelete(split)
                        com.palan.hisaab.data.HistorySwipeAction.SHARE -> onShare(split)
                        else -> Unit
                    }
                }
            ) {
                SplitHistoryCard(split, onClick = { onOpenSplitDetails(split.record.id) })
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(40.dp)) }
    }
}

/** The strip shown under a History row while it's dragged; null means that direction does nothing (unset, or not valid for this list). */
@Composable
private fun historyReveal(action: com.palan.hisaab.data.HistorySwipeAction, forSplits: Boolean, starred: Boolean): SwipeReveal? {
    val allowed = if (forSplits) com.palan.hisaab.data.SPLIT_SWIPE_OPTIONS else com.palan.hisaab.data.SINGULAR_SWIPE_OPTIONS
    if (action !in allowed) return null
    return when (action) {
        com.palan.hisaab.data.HistorySwipeAction.EDIT -> SwipeReveal("Edit", Icons.Filled.Edit, MaterialTheme.colorScheme.primary)
        com.palan.hisaab.data.HistorySwipeAction.DELETE -> SwipeReveal("Delete", Icons.Filled.Delete, MaterialTheme.colorScheme.error)
        com.palan.hisaab.data.HistorySwipeAction.STAR -> SwipeReveal(if (starred) "Unstar" else "Star", Icons.Filled.Star, Color(0xFFF2B53C))
        com.palan.hisaab.data.HistorySwipeAction.SHARE -> SwipeReveal("Share", Icons.Filled.Share, MaterialTheme.colorScheme.primary)
        com.palan.hisaab.data.HistorySwipeAction.NONE -> null
    }
}

private fun shareSplitSummary(context: android.content.Context, split: com.palan.hisaab.data.SplitStatusSummary) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, com.palan.hisaab.ui.split.buildSplitShareText(split))
    }
    context.startActivity(android.content.Intent.createChooser(send, "Share split summary"))
}

/** History mode, "Singular Transaction" tab: every non-split transaction across all accounts, most recent first. Tap one to open its account. */
@Composable
private fun SingularHistoryList(
    viewModel: HomeViewModel,
    searching: Boolean,
    showCategory: Boolean,
    swipe: com.palan.hisaab.data.HistorySwipeConfig,
    swipesOn: Boolean,
    onOpenAccount: (Long) -> Unit,
    onEdit: (com.palan.hisaab.data.entity.Transaction) -> Unit,
    onDelete: (com.palan.hisaab.data.entity.Transaction) -> Unit,
    onStar: (com.palan.hisaab.data.entity.Transaction) -> Unit
) {
    val items by viewModel.singularTransactions.collectAsState()
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (searching) "No matching transactions." else "No transactions yet.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    // The list arrives newest-first, so grouping by day keeps both the day order and each day's
    // internal order. Undated transactions have no day to sit under and collect at the end.
    val dayFormat = remember { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.getDefault()) }
    val grouped = remember(items) {
        items.groupBy { row -> row.transaction.date?.let { dayFormat.format(Date(it)) } ?: "No date" }
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = Spacing.normal, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.tight)
    ) {
        grouped.forEach { (day, rows) ->
            item(key = "day_$day") {
                Text(
                    day,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                )
            }
            items(rows, key = { it.transaction.id }) { row ->
                SwipeRevealRow(
                    leftToRight = if (swipesOn) historyReveal(swipe.leftToRight, forSplits = false, starred = row.transaction.starred) else null,
                    rightToLeft = if (swipesOn) historyReveal(swipe.rightToLeft, forSplits = false, starred = row.transaction.starred) else null,
                    onTrigger = { ltr ->
                        when (if (ltr) swipe.leftToRight else swipe.rightToLeft) {
                            com.palan.hisaab.data.HistorySwipeAction.EDIT -> onEdit(row.transaction)
                            com.palan.hisaab.data.HistorySwipeAction.DELETE -> onDelete(row.transaction)
                            com.palan.hisaab.data.HistorySwipeAction.STAR -> onStar(row.transaction)
                            else -> Unit
                        }
                    }
                ) {
                    SingularTransactionCard(row, showCategory, onClick = { onOpenAccount(row.transaction.accountId) })
                }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(40.dp)) }
    }
}

@Composable
private fun SingularTransactionCard(row: TransactionWithAccount, showCategory: Boolean, onClick: () -> Unit) {
    val t = row.transaction
    val isPositive = (t.type == TransactionType.RECEIVED && !t.isLoan) || (t.type == TransactionType.SPENT && t.isLoan)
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
            TransactionLeadingIcon(t, showCategory = showCategory, dimmed = t.settled)
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t.description,
                        fontWeight = FontWeight.Medium,
                        color = if (t.settled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (t.pinned) {
                        Icon(Icons.Filled.PushPin, contentDescription = "Pinned", modifier = Modifier.padding(start = 6.dp).size(13.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                    }
                    if (t.starred) {
                        Icon(Icons.Filled.Star, contentDescription = "Starred", modifier = Modifier.padding(start = 4.dp).size(13.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                    }
                    if (t.settled) {
                        Text("  •  Cleared", style = MaterialTheme.typography.labelSmall, color = GreenReceived)
                    }
                }
                // The date sits in the day heading above, so the row stays to title, account, status and amount.
                Text(
                    row.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = Money.formatSigned(t.amountMinor, t.type, t.isLoan),
                fontWeight = FontWeight.Bold,
                color = if (t.settled) MaterialTheme.colorScheme.onSurfaceVariant else if (isPositive) GreenReceived else RedSpent
            )
        }
    }
}
