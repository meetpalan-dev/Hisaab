package com.palan.hisaab.ui.addtransaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import com.palan.hisaab.util.BillDetails
import com.palan.hisaab.ui.common.rememberBillPhotoPicker
import com.palan.hisaab.ui.common.BillPhotoViewer
import com.palan.hisaab.ui.common.BillThumbnail
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.common.CATEGORY_STYLES
import com.palan.hisaab.ui.common.CategoryBadge
import com.palan.hisaab.ui.common.categoryStyleFor
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import com.palan.hisaab.util.Money
import com.palan.hisaab.util.toDisplayString
import java.util.Date

/** The category names offered in the picker (see [CATEGORY_STYLES]). Transactions store just the name, so older free-text categories still display. */
val DEFAULT_CATEGORIES = CATEGORY_STYLES.map { it.name }

private data class TypeOption(val type: TransactionType, val label: String, val color: Color)

// Loan Given/Loan Taken are no longer separate transaction types — Received/Spent are the only
// choices here, with a "Loan" toggle further down flagging either one as a loan instead (see
// Transaction.isLoan). MIGRATION_6_7 converts every old LOAN_GIVEN/LOAN_TAKEN row before this
// screen ever loads, so there's no legacy type to special-case here anymore.
private val TYPE_OPTIONS = listOf(
    TypeOption(TransactionType.RECEIVED, "Received", GreenReceived),
    TypeOption(TransactionType.SPENT, "Spent", RedSpent)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionDialog(
    existing: Transaction?,
    autoFillTodayDate: Boolean,
    onDismiss: () -> Unit,
    onSave: (type: TransactionType, amountMinor: Long, description: String, date: Long?, category: String?, isLoan: Boolean, photoPath: String?) -> Unit,
    /** When set (the AI bill reader is configured), a "Read with AI" button appears once a photo is attached; it fills the form for the user to check. */
    photoReader: (suspend (photoName: String) -> Result<BillDetails>)? = null,
    onDelete: (() -> Unit)? = null,
    /** Star / un-star this transaction. Shown above "Mark as Settled" when editing, so a transaction can be starred whether or not Star is assigned to a swipe gesture. */
    /** Optional extra section shown at the top of the form (the Home screen's New Transaction uses it for choosing the account). */
    accountSection: (@Composable () -> Unit)? = null,
    /** Extra gate for Save, e.g. an account must be chosen. */
    saveEnabled: Boolean = true,
    onToggleStar: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onToggleArchive: (() -> Unit)? = null,
    onToggleSettled: (() -> Unit)? = null,
    /** When set, a new Received/Spent transaction can be marked "Settle Hisaab" — instead of saving normally, this is invoked so the caller can record it and automatically apply it against the account's outstanding hisaab. Only offered when creating a new transaction (not editing one). */
    onStartRepayment: ((type: TransactionType, amountMinor: Long, description: String, date: Long?) -> Unit)? = null
) {
    var type by remember { mutableStateOf(existing?.type ?: TransactionType.SPENT) }
    var amountText by remember {
        mutableStateOf(existing?.let { Money.format(it.amountMinor, withSymbol = false) } ?: "")
    }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var date by remember {
        mutableStateOf(
            existing?.date ?: (if (autoFillTodayDate) System.currentTimeMillis() else null)
        )
    }
    var category by remember { mutableStateOf(existing?.category) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf(existing?.photoPath) }
    var showPhotoViewer by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiMessage by remember { mutableStateOf<String?>(null) }
    val photoScope = rememberCoroutineScope()
    val photoActions = rememberBillPhotoPicker { stored ->
        photo = stored
        aiMessage = null
    }
    var isRepayment by remember { mutableStateOf(false) }
    var isLoan by remember { mutableStateOf(existing?.isLoan ?: false) }
    val repaymentEligible = existing == null && onStartRepayment != null &&
        (type == TransactionType.RECEIVED || type == TransactionType.SPENT)
    // A repayment is never itself a new loan — it's the money settling one back.
    val loanToggleVisible = !(isRepayment && repaymentEligible)
    val categoryStyle = categoryStyleFor(category)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) (if (accountSection != null) "New Transaction" else "Add Transaction") else "Edit Transaction", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (accountSection != null) {
                    accountSection()
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                }
                TypeSegment(selected = type, onSelect = { type = it })

                // -- The essentials: amount, what it was, when. Every row shares one look: a leading icon, then the value. --
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount") },
                    leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    leadingIcon = { Icon(Icons.Filled.EditNote, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )

                FieldRow(
                    icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = { showDatePicker = true },
                    bordered = true,
                    modifier = Modifier.padding(top = 10.dp),
                    trailing = if (date != null) {
                        {
                            IconButton(onClick = { date = null }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear date", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null
                ) {
                    Text("Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(date?.let { Date(it).toDisplayString() } ?: "None — tap to set", style = MaterialTheme.typography.bodyLarge)
                }

                FieldRow(
                    icon = {
                        if (categoryStyle != null) CategoryBadge(categoryStyle.icon, categoryStyle.color, size = 28.dp)
                        else Icon(Icons.Filled.MoreHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    onClick = { showCategorySheet = true },
                    bordered = true,
                    modifier = Modifier.padding(top = 10.dp),
                    trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                ) {
                    Text("Category (optional)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(categoryStyle?.name ?: "None", style = MaterialTheme.typography.bodyLarge)
                }

                // -- Bill photo: attach now, fill in the details later (or let the AI reader do it) --
                SectionLabel("Bill photo")
                val attached = photo
                if (attached == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = photoActions.takePhoto, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Take photo")
                        }
                        OutlinedButton(onClick = photoActions.pickFromGallery, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Gallery")
                        }
                    }
                    Text(
                        "Save with just a photo and fill in the details later.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BillThumbnail(attached, size = 84.dp, onClick = { showPhotoViewer = true })
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Row {
                                TextButton(onClick = photoActions.takePhoto) { Text("Retake") }
                                TextButton(onClick = { photo = null; aiMessage = null }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                            }
                            if (photoReader != null) {
                                OutlinedButton(
                                    enabled = !aiBusy,
                                    onClick = {
                                        aiBusy = true
                                        aiMessage = null
                                        photoScope.launch {
                                            photoReader(attached)
                                                .onSuccess { d ->
                                                    d.type?.let { type = it }
                                                    d.amountMinor?.let { amountText = Money.format(it, withSymbol = false) }
                                                    d.description?.let { description = it }
                                                    d.dateMillis?.let { date = it }
                                                    d.category?.let { category = it }
                                                    aiMessage = "Filled in — please check before saving"
                                                }
                                                .onFailure { aiMessage = "Couldn't read it: ${it.message ?: "unknown error"}" }
                                            aiBusy = false
                                        }
                                    }
                                ) {
                                    if (aiBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(if (aiBusy) "  Reading…" else "  Read with AI")
                                }
                            }
                        }
                    }
                    aiMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                    }
                }

                // -- Less common options, grouped quietly below --
                if (loanToggleVisible || repaymentEligible) {
                    SectionLabel("Other details")
                    if (loanToggleVisible) {
                        ToggleRow(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = "Loan",
                            subtitle = if (type == TransactionType.SPENT) "A loan you gave — they owe this back to you" else "A loan you took — you owe this back to them",
                            checked = isLoan,
                            onCheckedChange = { isLoan = it }
                        )
                    }
                    if (repaymentEligible) {
                        ToggleRow(
                            icon = Icons.Filled.DoneAll,
                            title = "Settle Hisaab",
                            subtitle = if (type == TransactionType.SPENT) "This amount will automatically be applied against what you owe them, oldest first" else "This amount will automatically be applied against what they owe you, oldest first",
                            checked = isRepayment,
                            onCheckedChange = { isRepayment = it }
                        )
                    }
                }

                // -- Actions on an existing transaction: one compact row of icon buttons, lit when on --
                if (onToggleStar != null || onTogglePin != null || onToggleArchive != null || onToggleSettled != null || onDelete != null) {
                    SectionLabel("Actions")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (onToggleStar != null) {
                            val starred = existing?.starred == true
                            ActionIcon(if (starred) Icons.Filled.Star else Icons.Filled.StarBorder, if (starred) "Remove star" else "Star transaction", active = starred, onClick = onToggleStar)
                        }
                        if (onTogglePin != null) {
                            val pinned = existing?.pinned == true
                            ActionIcon(Icons.Filled.PushPin, if (pinned) "Unpin" else "Pin to top", active = pinned, onClick = onTogglePin)
                        }
                        if (onToggleArchive != null) {
                            val archived = existing?.archived == true
                            ActionIcon(if (archived) Icons.Filled.Unarchive else Icons.Filled.Archive, if (archived) "Unarchive" else "Archive", active = archived, onClick = onToggleArchive)
                        }
                        if (onToggleSettled != null) {
                            val settled = existing?.settled == true
                            ActionIcon(if (settled) Icons.Filled.Restore else Icons.Filled.Check, if (settled) "Restore to Active" else "Mark as Settled", active = settled, onClick = onToggleSettled)
                        }
                        if (onDelete != null) {
                            ActionIcon(Icons.Filled.Delete, "Delete transaction", active = false, onClick = onDelete, tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val minor = Money.rupeeStringToMinor(amountText)
                    // A photo is enough on its own: the entry is saved with amount 0 as "details pending".
                    val photoOnly = photo != null && (minor <= 0 || description.isBlank())
                    if (saveEnabled && ((minor > 0 && description.isNotBlank()) || photoOnly)) {
                        if (isRepayment && repaymentEligible && !photoOnly) {
                            onStartRepayment?.invoke(type, minor, description.trim(), date)
                        } else {
                            onSave(type, minor.coerceAtLeast(0L), description.trim().ifBlank { "Bill photo" }, date, category, isLoan, photo)
                        }
                    }
                }
            ) {
                val detailsMissing = photo != null && (Money.rupeeStringToMinor(amountText) <= 0 || description.isBlank())
                Text(if (detailsMissing) "Save photo" else if (isRepayment && repaymentEligible) "Settle" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showPhotoViewer) {
        photo?.let { BillPhotoViewer(it, onDismiss = { showPhotoViewer = false }) }
    }

    if (showCategorySheet) {
        CategorySheet(
            selected = category,
            onSelect = { picked ->
                category = picked
                showCategorySheet = false
            },
            onDismiss = { showCategorySheet = false }
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    date = pickerState.selectedDateMillis ?: date
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** Received | Spent as one calm pill, the selected side tinted with its own colour (green / red). */
@Composable
private fun TypeSegment(selected: TransactionType, onSelect: (TransactionType) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(4.dp)
    ) {
        TYPE_OPTIONS.forEach { option ->
            val isSelected = selected == option.type
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) option.color.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelect(option.type) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    option.label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) option.color else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    HorizontalDivider(modifier = Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

/** A form row: a leading icon, a small label over its value, and an optional trailing control. */
@Composable
private fun FieldRow(
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    bordered: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    // Bordered rows match the outlined text fields above them (same corner, outline and 56dp height),
    // so the whole form lines up as one column.
    val shape = RoundedCornerShape(if (bordered) 4.dp else 12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (bordered) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (bordered) Modifier.padding(horizontal = 12.dp).height(56.dp) else Modifier.padding(horizontal = 4.dp, vertical = 10.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(36.dp), contentAlignment = Alignment.CenterStart) { icon() }
        Column(modifier = Modifier.weight(1f), content = content)
        trailing?.invoke()
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    FieldRow(
        icon = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { onCheckedChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One icon in the Actions row: tonal-filled when switched on (starred, pinned, archived, settled), plain when off. */
@Composable
private fun ActionIcon(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    if (active) {
        FilledTonalIconButton(onClick = onClick) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.primary)
        }
    } else {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = description, tint = tint)
        }
    }
}

/**
 * Colour-coded category grid, anchored to the bottom of the screen. Built on its own [Dialog]
 * window rather than ModalBottomSheet: a bottom sheet's window sits *beneath* the Add/Edit dialog
 * that opened it, so it appeared behind it. A dialog opened later always stacks on top, and tapping
 * the dim area closes only this picker, never the form underneath. Tapping the selected category
 * again clears it.
 */
@Composable
private fun CategorySheet(selected: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    val selectedStyle = categoryStyleFor(selected)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    // Swallow taps on the sheet itself so they don't count as taps on the dim area.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Select Category", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(CATEGORY_STYLES) { style ->
                            val isSelected = selectedStyle?.name.equals(style.name, ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(if (isSelected) null else style.name) }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .then(if (isSelected) Modifier.border(BorderStroke(2.dp, style.color), CircleShape) else Modifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CategoryBadge(style.icon, style.color, size = 50.dp)
                                }
                                Text(
                                    style.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
