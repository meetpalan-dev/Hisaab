package com.palan.hisaab.ui.settings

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
    var historySplitsTab by remember { mutableStateOf(false) }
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
        LazyColumn(modifier = Modifier.fillMaxWidth().padding(padding)) {
            item { SectionHeader("Appearance") }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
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
            }
            item {
                SettingRow(
                    title = "Material You",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                        "Match app colors to your wallpaper (Android 12+) — overrides the theme choice above"
                    else
                        "Requires Android 12 or newer — not available on this device",
                    checked = settings.useMaterialYou,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onCheckedChange = viewModel::setUseMaterialYou
                )
            }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Accent color", style = MaterialTheme.typography.titleMedium)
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

            item { HorizontalDivider() }
            item { SectionHeader("Transaction Display") }
            item {
                SettingRow(
                    title = "Group by month",
                    subtitle = "Show Active/All/Cleared transaction lists grouped under month headers",
                    checked = settings.groupByMonth,
                    onCheckedChange = viewModel::setGroupByMonth
                )
            }
            item {
                SettingRow(
                    title = "Show categories",
                    subtitle = "Show each transaction's category tag in the list",
                    checked = settings.showCategories,
                    onCheckedChange = viewModel::setShowCategories
                )
            }
            item {
                SettingRow(
                    title = "Newest first",
                    subtitle = if (settings.sortNewestFirst) "Transactions are sorted newest to oldest" else "Transactions are sorted oldest to newest",
                    checked = settings.sortNewestFirst,
                    onCheckedChange = viewModel::setSortNewestFirst
                )
            }

            item { HorizontalDivider() }
            item { SectionHeader("Swipe Gestures") }
            item {
                SettingRow(
                    title = "Enable swipe gestures",
                    subtitle = "Swipe a transaction row in an account to run an action",
                    checked = settings.swipeToSettleEnabled,
                    onCheckedChange = viewModel::setSwipeToSettleEnabled
                )
            }
            item {
                Text(
                    "Swipe a row from left to right or from right to left to run the action you assign below. " +
                        "Active, All and Cleared each have their own pair. Settle and Restore only apply where they make sense " +
                        "(a cleared transaction can't be settled again), Delete always asks first, and Archive hides a transaction " +
                        "from the lists without changing your balance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    SwipeTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = swipeTab == tab,
                            onClick = { swipeTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = SwipeTab.entries.size),
                            enabled = settings.swipeToSettleEnabled
                        ) { Text(tab.label) }
                    }
                }
            }
            item {
                val config = settings.swipeActions[swipeTab] ?: defaultSwipeConfig(swipeTab)
                Column {
                    SwipeActionRow(
                        label = "Swipe Left to Right",
                        value = config.leftToRight,
                        enabled = settings.swipeToSettleEnabled,
                        onChange = { viewModel.setSwipeAction(swipeTab, true, it) }
                    )
                    SwipeActionRow(
                        label = "Swipe Right to Left",
                        value = config.rightToLeft,
                        enabled = settings.swipeToSettleEnabled,
                        onChange = { viewModel.setSwipeAction(swipeTab, false, it) }
                    )
                }
            }
            item {
                SettingRow(
                    title = "Confirm before settling",
                    subtitle = "Ask before marking a transaction as settled",
                    checked = settings.confirmBeforeSettle,
                    enabled = settings.swipeToSettleEnabled,
                    onCheckedChange = viewModel::setConfirmBeforeSettle
                )
            }
            item {
                SettingRow(
                    title = "Enable Undo",
                    subtitle = "Show a brief Undo option after a swipe action (settle, restore, star, pin or archive)",
                    checked = settings.undoEnabled,
                    enabled = settings.swipeToSettleEnabled,
                    onCheckedChange = viewModel::setUndoEnabled
                )
            }

            item { HorizontalDivider() }
            item { SectionHeader("Account List") }
            item {
                SettingRow(
                    title = "Hide zero-balance accounts",
                    subtitle = "Don't show accounts on the home screen whose balance is exactly ₹0",
                    checked = settings.hideZeroBalanceAccounts,
                    onCheckedChange = viewModel::setHideZeroBalanceAccounts
                )
            }
            item {
                SettingRow(
                    title = "Pin 'Me' (Personal Expenses) to top",
                    subtitle = "The \"Me\" account always stays pinned at the very top of the home list, above your other pinned accounts, regardless of recent activity",
                    checked = settings.pinMeToTop,
                    onCheckedChange = viewModel::setPinMeToTop
                )
            }
            item {
                SettingRow(
                    title = "Auto-fill today's date",
                    subtitle = "When off, a transaction saved without picking a date is stored with no date instead of defaulting to today",
                    checked = settings.autoFillTodayDate,
                    onCheckedChange = viewModel::setAutoFillTodayDate
                )
            }

            item { HorizontalDivider() }
            item { SectionHeader("History Swipes") }
            item {
                Text(
                    "In Home's History view, drag a row toward the right edge (left to right) or the left edge (right to left). " +
                        "By default right-swipe edits and left-swipe deletes; Delete always asks first. Transactions and splits each have their own pair. " +
                        "These follow the \"Enable swipe gestures\" switch above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    listOf("Transactions" to false, "Splits" to true).forEachIndexed { index, (label, isSplits) ->
                        SegmentedButton(
                            selected = historySplitsTab == isSplits,
                            onClick = { historySplitsTab = isSplits },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            enabled = settings.swipeToSettleEnabled
                        ) { Text(label) }
                    }
                }
            }
            item {
                val config = if (historySplitsTab) settings.historySwipeSplit else settings.historySwipeSingular
                val choices = if (historySplitsTab) com.palan.hisaab.data.SPLIT_SWIPE_OPTIONS else com.palan.hisaab.data.SINGULAR_SWIPE_OPTIONS
                Column {
                    OptionRow(
                        title = "Swipe Left to Right",
                        subtitle = "",
                        value = config.leftToRight.label,
                        options = choices.map { it.label },
                        onSelect = { viewModel.setHistorySwipe(historySplitsTab, true, choices[it]) }
                    )
                    OptionRow(
                        title = "Swipe Right to Left",
                        subtitle = "",
                        value = config.rightToLeft.label,
                        options = choices.map { it.label },
                        onSelect = { viewModel.setHistorySwipe(historySplitsTab, false, choices[it]) }
                    )
                }
            }

            item { HorizontalDivider() }
            item { SectionHeader("AI bill reader (optional)") }
            item {
                Text(
                    "Attach a photo of a bill to a transaction and let Claude or ChatGPT read the amount, shop, date and category. " +
                        "It uses your own API key, which stays on this phone. When you use it, that bill photo is sent to the provider you pick " +
                        "and your account with them is charged. Results are suggestions — always check them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            item {
                OptionRow(
                    title = "Provider",
                    subtitle = "Off keeps everything on your phone and nothing is ever sent.",
                    value = settings.aiProvider.label,
                    options = com.palan.hisaab.data.AiProvider.entries.map { it.label },
                    onSelect = { index -> viewModel.setAiProvider(com.palan.hisaab.data.AiProvider.entries[index]) }
                )
            }
            if (settings.aiProvider != com.palan.hisaab.data.AiProvider.OFF) {
                item {
                    var keyText by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }
                    androidx.compose.material3.OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it; viewModel.setAiApiKey(it) },
                        label = { Text("API key") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
                item {
                    var modelText by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }
                    androidx.compose.material3.OutlinedTextField(
                        value = modelText,
                        onValueChange = { modelText = it; viewModel.setAiModel(it) },
                        label = { Text("Model (blank = ${settings.aiProvider.defaultModel})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
                item {
                    SettingRow(
                        title = "Read photo-only entries automatically",
                        subtitle = "When you save a bill photo without details, fill them in in the background and mark the entry \"Check details\"",
                        checked = settings.aiAutoFill,
                        onCheckedChange = viewModel::setAiAutoFill
                    )
                }
            }

            item { HorizontalDivider() }
            item { SectionHeader("Messaging") }
            item {
                OptionRow(
                    title = "Message button opens",
                    subtitle = "For accounts with a phone number, the Message button sends the transaction summary via SMS or WhatsApp, already filled in so you only press Send.",
                    value = settings.messageApp.label,
                    options = MessageApp.entries.map { it.label },
                    onSelect = { index -> viewModel.setMessageApp(MessageApp.entries[index]) }
                )
            }

            item { HorizontalDivider() }
            item { SectionHeader("Backup and Data") }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    androidx.compose.material3.TextButton(onClick = transfer.exportBackup) { Text("Export backup (JSON, all accounts)") }
                    androidx.compose.material3.TextButton(onClick = transfer.importFromJson) { Text("Import from JSON (backup or single account)") }
                    androidx.compose.material3.TextButton(onClick = transfer.importFromExcel) { Text("Import from Excel") }
                    androidx.compose.material3.TextButton(onClick = transfer.importFromText) { Text("Import from text") }
                    Text(
                        "Single-account export lives in each account's Share menu. JSON keeps splits and settlements intact; Excel and text carry the transaction lines only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            item { HorizontalDivider() }
            item { SectionHeader("Help") }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenGuide).padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Text("How to use Hisaab", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "A short walkthrough of accounts, transactions, settling up, splits and shortcuts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { HorizontalDivider() }
            item { SectionHeader("About") }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("हिसाब (Hisaab)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Version $versionName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp)) }
        }
    }

    transfer.dialogs()
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
    )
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** One "Swipe Left to Right" / "Swipe Right to Left" selector: the current action on a button that opens a menu of every action. */
@Composable
private fun SwipeActionRow(label: String, value: SwipeAction, enabled: Boolean, onChange: (SwipeAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(value.label) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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

/** A titled row whose current value opens a small menu of options — used for "Message button opens". */
@Composable
private fun OptionRow(title: String, subtitle: String, value: String, options: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text(value) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEachIndexed { index, label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; onSelect(index) })
                    }
                }
            }
        }
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
