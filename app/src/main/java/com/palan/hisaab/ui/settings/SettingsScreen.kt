package com.palan.hisaab.ui.settings

import com.palan.hisaab.ui.common.ThemedDropdownMenu
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.palan.hisaab.data.AccentColor
import com.palan.hisaab.data.MessageApp
import com.palan.hisaab.data.SettingsRepository
import com.palan.hisaab.data.SwipeAction
import com.palan.hisaab.data.SwipeTab
import com.palan.hisaab.data.defaultSwipeConfig
import com.palan.hisaab.data.ThemeMode
import com.palan.hisaab.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    repository: com.palan.hisaab.data.HisaabRepository,
    onOpenAccount: (Long) -> Unit,
    onOpenGuide: () -> Unit,
    onBack: () -> Unit
) {
    val factory = remember { viewModelFactory { initializer { SettingsViewModel(settingsRepository) } } }
    val viewModel: SettingsViewModel = viewModel(factory = factory)
    val settings by viewModel.settings.collectAsState()
    val transfer = com.palan.hisaab.ui.common.rememberDataTransfer(repository, onOpenAccount)
    var swipeTab by remember { mutableStateOf(SwipeTab.ACTIVE) }
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "—"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            // ---------- Appearance ----------
            item {
                SettingsBlock("Appearance", Icons.Filled.Palette) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Theme", style = MaterialTheme.typography.titleMedium)
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
                        Row {
                            listOf(ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark", ThemeMode.SYSTEM to "Follow system").forEach { (mode, label) ->
                                FilterChip(
                                    selected = settings.themeMode == mode && !settings.useMaterialYou,
                                    onClick = { viewModel.setThemeMode(mode); if (settings.useMaterialYou) viewModel.setUseMaterialYou(false) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                    SettingRow(
                        title = "Material You",
                        subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Use your wallpaper's colours" else "Needs Android 12 or newer",
                        checked = settings.useMaterialYou,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onCheckedChange = viewModel::setUseMaterialYou
                    )
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Accent colour", style = MaterialTheme.typography.titleMedium)
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
                        Row {
                            listOf(AccentColor.GOLD to "Gold", AccentColor.BLUE to "Blue", AccentColor.GREEN to "Green", AccentColor.ROSE to "Rose").forEach { (color, label) ->
                                FilterChip(
                                    selected = settings.accentColor == color,
                                    onClick = { viewModel.setAccentColor(color) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ---------- Home ----------
            item {
                SettingsBlock("Home", Icons.Filled.Home) {
                    SettingRow(
                        title = "Pin Me to the top",
                        subtitle = "Keep your personal account first",
                        checked = settings.pinMeToTop,
                        onCheckedChange = viewModel::setPinMeToTop
                    )
                    SettingRow(
                        title = "Hide empty accounts",
                        subtitle = "Hide accounts sitting at ₹0",
                        checked = settings.hideZeroBalanceAccounts,
                        onCheckedChange = viewModel::setHideZeroBalanceAccounts
                    )
                }
            }

            // ---------- Account ----------
            item {
                SettingsBlock("Account", Icons.Filled.Person) {
                    OptionRow(
                        title = "Message button",
                        subtitle = "",
                        value = settings.messageApp.label,
                        options = MessageApp.entries.map { it.label },
                        onSelect = { index -> viewModel.setMessageApp(MessageApp.entries[index]) }
                    )
                }
            }

            // ---------- Reminders ----------
            item {
                val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                ) { }
                SettingsBlock("Reminders", Icons.Filled.Notifications) {
                    OptionRow(
                        title = "Pending balances",
                        subtitle = "A notification on this phone",
                        value = settings.reminderFrequency.label,
                        options = com.palan.hisaab.data.ReminderFrequency.entries.map { it.label },
                        onSelect = { index ->
                            val chosen = com.palan.hisaab.data.ReminderFrequency.entries[index]
                            viewModel.setReminderFrequency(chosen)
                            com.palan.hisaab.util.ReminderScheduler.apply(context, chosen, replace = true)
                            if (chosen != com.palan.hisaab.data.ReminderFrequency.OFF && Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    )
                    Text(
                        "Lists who still has a balance, around 10 in the morning. Nothing is sent to anyone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            // ---------- Transactions ----------
            item {
                SettingsBlock("Transactions", Icons.Filled.Receipt) {
                    SettingRow(
                        title = "Group by month",
                        subtitle = "Month headings in the list",
                        checked = settings.groupByMonth,
                        onCheckedChange = viewModel::setGroupByMonth
                    )
                    SettingRow(
                        title = "Show categories",
                        subtitle = "Category icon and name on each entry",
                        checked = settings.showCategories,
                        onCheckedChange = viewModel::setShowCategories
                    )
                    SettingRow(
                        title = "Newest first",
                        subtitle = if (settings.sortNewestFirst) "Latest entries at the top" else "Oldest entries at the top",
                        checked = settings.sortNewestFirst,
                        onCheckedChange = viewModel::setSortNewestFirst
                    )
                    SettingRow(
                        title = "Fill in today's date",
                        subtitle = "Use today when no date is picked",
                        checked = settings.autoFillTodayDate,
                        onCheckedChange = viewModel::setAutoFillTodayDate
                    )
                    SubLabel("Swipes")
                    SettingRow(
                        title = "Swipe gestures",
                        subtitle = "Swipe an entry to act on it",
                        checked = settings.swipeToSettleEnabled,
                        onCheckedChange = viewModel::setSwipeToSettleEnabled
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SwipeTab.entries.forEachIndexed { index, tab ->
                            SegmentedButton(
                                selected = swipeTab == tab,
                                onClick = { swipeTab = tab },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = SwipeTab.entries.size),
                                enabled = settings.swipeToSettleEnabled
                            ) { Text(tab.label) }
                        }
                    }
                    val config = settings.swipeActions[swipeTab] ?: defaultSwipeConfig(swipeTab)
                    SwipeActionRow(
                        label = "Swipe right",
                        value = config.leftToRight,
                        enabled = settings.swipeToSettleEnabled,
                        onChange = { viewModel.setSwipeAction(swipeTab, true, it) }
                    )
                    SwipeActionRow(
                        label = "Swipe left",
                        value = config.rightToLeft,
                        enabled = settings.swipeToSettleEnabled,
                        onChange = { viewModel.setSwipeAction(swipeTab, false, it) }
                    )
                    SettingRow(
                        title = "Ask before settling",
                        subtitle = "Confirm first",
                        checked = settings.confirmBeforeSettle,
                        enabled = settings.swipeToSettleEnabled,
                        onCheckedChange = viewModel::setConfirmBeforeSettle
                    )
                    SettingRow(
                        title = "Undo",
                        subtitle = "Show Undo after a swipe",
                        checked = settings.undoEnabled,
                        enabled = settings.swipeToSettleEnabled,
                        onCheckedChange = viewModel::setUndoEnabled
                    )
                }
            }

            // ---------- Splits ----------
            item {
                SettingsBlock("Splits", Icons.AutoMirrored.Filled.CallSplit) {
                    SubLabel("Swipes in the history list")
                    val splitChoices = com.palan.hisaab.data.SPLIT_SWIPE_OPTIONS
                    OptionRow(
                        title = "Swipe right",
                        subtitle = "",
                        value = settings.historySwipeSplit.leftToRight.label,
                        options = splitChoices.map { it.label },
                        enabled = settings.swipeToSettleEnabled,
                        onSelect = { viewModel.setHistorySwipe(true, true, splitChoices[it]) }
                    )
                    OptionRow(
                        title = "Swipe left",
                        subtitle = "",
                        value = settings.historySwipeSplit.rightToLeft.label,
                        options = splitChoices.map { it.label },
                        enabled = settings.swipeToSettleEnabled,
                        onSelect = { viewModel.setHistorySwipe(true, false, splitChoices[it]) }
                    )
                }
            }

            // ---------- History ----------
            item {
                SettingsBlock("History", Icons.Filled.History) {
                    SubLabel("Swipes in the history list")
                    val choices = com.palan.hisaab.data.SINGULAR_SWIPE_OPTIONS
                    OptionRow(
                        title = "Swipe right",
                        subtitle = "",
                        value = settings.historySwipeSingular.leftToRight.label,
                        options = choices.map { it.label },
                        enabled = settings.swipeToSettleEnabled,
                        onSelect = { viewModel.setHistorySwipe(false, true, choices[it]) }
                    )
                    OptionRow(
                        title = "Swipe left",
                        subtitle = "",
                        value = settings.historySwipeSingular.rightToLeft.label,
                        options = choices.map { it.label },
                        enabled = settings.swipeToSettleEnabled,
                        onSelect = { viewModel.setHistorySwipe(false, false, choices[it]) }
                    )
                }
            }

            // ---------- Bill photos / AI ----------
            item {
                SettingsBlock("Bill reader", Icons.Filled.PhotoCamera) {
                    OptionRow(
                        title = "Provider",
                        subtitle = "Off keeps bill photos on your phone",
                        value = settings.aiProvider.label,
                        options = com.palan.hisaab.data.AiProvider.entries.map { it.label },
                        onSelect = { index -> viewModel.setAiProvider(com.palan.hisaab.data.AiProvider.entries[index]) }
                    )
                    if (settings.aiProvider != com.palan.hisaab.data.AiProvider.OFF) {
                        var keyText by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }
                        androidx.compose.material3.OutlinedTextField(
                            value = keyText,
                            onValueChange = { keyText = it; viewModel.setAiApiKey(it) },
                            label = { Text("Your API key") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        var modelText by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }
                        androidx.compose.material3.OutlinedTextField(
                            value = modelText,
                            onValueChange = { modelText = it; viewModel.setAiModel(it) },
                            label = { Text("Model (blank = ${settings.aiProvider.defaultModel})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        SettingRow(
                            title = "Read photo-only entries",
                            subtitle = "Fill them in automatically",
                            checked = settings.aiAutoFill,
                            onCheckedChange = viewModel::setAiAutoFill
                        )
                        Text(
                            "Bill photos are sent to the provider you choose, using your own key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // ---------- Backup ----------
            item {
                SettingsBlock("Backup and import", Icons.Filled.Backup) {
                    ActionRow("Export backup", Icons.Filled.FileUpload, transfer.exportBackup)
                    ActionRow("Import file", Icons.Filled.FileDownload, transfer.importAny, "Backup, Excel, text or Google Pay PDF")
                    ActionRow("Import pasted text", Icons.Filled.ContentPaste, transfer.importFromText)
                }
            }

            // ---------- Help & about ----------
            item {
                SettingsBlock("Help", Icons.Filled.Info) {
                    ActionRow("How to use Hisaab", Icons.Filled.Info, onOpenGuide)
                    Text(
                        "हिसाब • version $versionName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp)) }
        }
    }

    transfer.dialogs()
}

/** One titled card per area of the app (Home, Account, Transactions…), so each setting sits in the block it belongs to. */
@Composable
private fun SettingsBlock(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

/** A small heading for a group of settings inside a block. */
@Composable
private fun SubLabel(text: String) {
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

/** A tappable row with an icon: export, import, help. */
@Composable
private fun ActionRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, subtitle: String = "") {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** A "Swipe right" / "Swipe left" selector: the current action on a button that opens a menu of every action. */
@Composable
private fun SwipeActionRow(label: String, value: SwipeAction, enabled: Boolean, onChange: (SwipeAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(value.label) }
            ThemedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                SwipeAction.entries.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        onClick = {
                            expanded = false
                            onChange(action)
                        }
                    )
                }
            }
        }
    }
}

/** A titled row whose current value opens a small menu of options. */
@Composable
private fun OptionRow(title: String, subtitle: String, value: String, options: List<String>, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(value) }
                ThemedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEachIndexed { index, label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(index) })
                    }
                }
            }
        }
    }
}
