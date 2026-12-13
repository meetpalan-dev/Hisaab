package com.palan.hisaab.ui.importstatement

import com.palan.hisaab.ui.common.ThemedAlertDialog
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.UPI_ACCOUNT_NAME
import com.palan.hisaab.data.UpiImportResult
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import com.palan.hisaab.util.GpayParseResult
import com.palan.hisaab.util.Money
import com.palan.hisaab.util.extractPdfText
import com.palan.hisaab.util.parseGpayStatement
import com.palan.hisaab.util.upiSourceLabel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface ImportState {
    data object Reading : ImportState
    data class Failed(val message: String) : ImportState
    data class Ready(val parsed: GpayParseResult, val alreadyThere: Int) : ImportState
    data class Done(val result: UpiImportResult) : ImportState
}

/**
 * Shown when a Google Pay statement PDF is shared into Hisaab: reads it, previews what's in it
 * (and how much is already imported), then adds the new payments to the "UPI" account on request.
 */
@Composable
fun GpayImportHost(
    uri: Uri,
    repository: HisaabRepository,
    onClose: () -> Unit,
    onOpenAccount: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(uri) { mutableStateOf<ImportState>(ImportState.Reading) }

    LaunchedEffect(uri) {
        state = runCatching {
            val parsed = parseGpayStatement(extractPdfText(context, uri))
            when {
                !parsed.isGpayStatement -> ImportState.Failed("This doesn't look like a Google Pay transaction statement.")
                parsed.entries.isEmpty() -> ImportState.Failed("No payments could be read from this statement.")
                else -> ImportState.Ready(parsed, repository.countExistingExternalIds(parsed.entries.map { it.externalId }))
            }
        }.getOrElse { ImportState.Failed("Couldn't read this PDF (${it.message ?: "unknown error"}).") }
    }

    val current = state
    ThemedAlertDialog(
        onDismissRequest = { if (current !is ImportState.Reading) onClose() },
        title = { Text("Google Pay statement") },
        text = {
            when (current) {
                ImportState.Reading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    Text("Reading the statement…")
                }
                is ImportState.Failed -> Text(current.message)
                is ImportState.Ready -> {
                    val entries = current.parsed.entries
                    val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
                    val from = entries.minOf { it.dateMillis }
                    val to = entries.maxOf { it.dateMillis }
                    val spent = entries.filter { !it.received }.sumOf { it.amountMinor }
                    val received = entries.filter { it.received }.sumOf { it.amountMinor }
                    val fresh = entries.size - current.alreadyThere
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(upiSourceLabel(current.parsed.sourceKey), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("${entries.size} payments, ${fmt.format(Date(from))} – ${fmt.format(Date(to))}", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Spent", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Money.format(spent), color = RedSpent)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Received", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Money.format(received), color = GreenReceived)
                        }
                        Text(
                            if (fresh == 0) "All of these are already in Hisaab. Tap Update to tag them with this app and number; your edits are kept."
                            else "$fresh will be added to the \"$UPI_ACCOUNT_NAME\" account" +
                                if (current.alreadyThere > 0) "; ${current.alreadyThere} already imported will be skipped." else ".",
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        if (current.parsed.unreadable > 0) {
                            Text(
                                "${current.parsed.unreadable} entries couldn't be read and are left out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                is ImportState.Done -> Text(
                    if (current.result.added == 0) "Nothing new to add. All ${current.result.duplicates} were already imported" +
                        (if (current.result.linked > 0) ", ${current.result.linked} updated with this app and number." else ".")
                    else "Added ${current.result.added} payments to \"$UPI_ACCOUNT_NAME\"" +
                        (if (current.result.duplicates > 0) ", skipped ${current.result.duplicates} already imported" else "") +
                        (if (current.result.linked > 0) ", ${current.result.linked} updated with this app and number." else ".")
                )
            }
        },
        confirmButton = {
            when (current) {
                is ImportState.Ready -> {
                    val fresh = current.parsed.entries.size - current.alreadyThere
                    TextButton(onClick = {
                        scope.launch { state = ImportState.Done(repository.importUpiStatement(current.parsed.entries)) }
                    }) { Text(if (fresh > 0) "Import $fresh" else "Update") }
                }
                is ImportState.Done -> {
                    val id = current.result.accountId
                    if (id != null) TextButton(onClick = { onOpenAccount(id) }) { Text("Open $UPI_ACCOUNT_NAME") }
                    else TextButton(onClick = onClose) { Text("Close") }
                }
                is ImportState.Failed -> TextButton(onClick = onClose) { Text("OK") }
                ImportState.Reading -> Unit
            }
        },
        dismissButton = {
            when (current) {
                is ImportState.Ready -> TextButton(onClick = onClose) { Text("Cancel") }
                is ImportState.Done -> if (current.result.accountId != null) TextButton(onClick = onClose) { Text("Close") }
                else -> Unit
            }
        }
    )
}
