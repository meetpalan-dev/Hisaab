package com.palan.hisaab.ui.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.SplitOverallStatus
import com.palan.hisaab.data.SplitParticipantStatus
import com.palan.hisaab.data.SplitStatusSummary
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent
import com.palan.hisaab.ui.theme.Spacing
import com.palan.hisaab.util.Money
import com.palan.hisaab.util.toDisplayString
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitHistoryScreen(
    repository: HisaabRepository,
    onBack: () -> Unit,
    onOpenSplitDetails: (Long) -> Unit
) {
    val splits by repository.observeSplitHistoryWithStatus().collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Split History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (splits.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(Spacing.normal),
            ) {
                Text(
                    "No splits yet — expenses you split will show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.normal),
                verticalArrangement = Arrangement.spacedBy(Spacing.tight)
            ) {
                items(splits, key = { it.record.id }) { split ->
                    SplitHistoryCard(split, onClick = { onOpenSplitDetails(split.record.id) })
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: SplitOverallStatus): Pair<String, Color> = when (status) {
    SplitOverallStatus.ACTIVE -> "Active" to MaterialTheme.colorScheme.onSurfaceVariant
    SplitOverallStatus.PARTIALLY_SETTLED -> "Partially Settled" to MaterialTheme.colorScheme.primary
    SplitOverallStatus.FULLY_SETTLED -> "Fully Settled" to GreenReceived
}

/** Plain-text summary of a split — who paid, each person's share and live status — for the Android share sheet. */
fun buildSplitShareText(split: SplitStatusSummary): String {
    val sb = StringBuilder()
    sb.appendLine("Split: ${split.record.description}")
    sb.appendLine("${Date(split.record.date).toDisplayString()} • Paid by ${split.record.payerName}")
    sb.appendLine("Total: ${Money.format(split.record.totalMinor)}")
    sb.appendLine()
    split.participants.sortedByDescending { it.isPayer }.forEach { p ->
        val status = when {
            p.isPayer -> "paid"
            !p.recorded -> "not tracked"
            p.settled -> "settled"
            p.recoveredMinor > 0L -> "${Money.format(p.remainingMinor)} remaining"
            else -> "unsettled"
        }
        sb.appendLine("• ${p.name}: ${Money.format(p.amountMinor)} ($status)")
    }
    sb.appendLine()
    if (split.totalRecoveredMinor > 0L || split.totalRemainingMinor > 0L) {
        sb.appendLine("Recovered: ${Money.format(split.totalRecoveredMinor)}")
        sb.appendLine("Remaining: ${Money.format(split.totalRemainingMinor)}")
    }
    sb.append("Status: ${splitRoleStatus(split).text}")
    return sb.toString()
}

enum class StatusTone { DONE, PROGRESS, PENDING, NEUTRAL }

/** A short, role-aware status line for a split — see [splitRoleStatus]. */
data class SplitRoleStatus(val text: String, val tone: StatusTone)

/**
 * The one-line status shown on compact split cards, from "Me"'s point of view. When Me paid it's
 * recovery progress ("2 of 4 settled • ₹300 unpaid"); when someone else paid it's simply whether
 * Me has paid that person back, however many people shared the bill.
 */
fun splitRoleStatus(split: SplitStatusSummary): SplitRoleStatus {
    val payerIsMe = split.record.meTransactionId != null
    if (payerIsMe) {
        val owing = split.participants.filter { !it.isPayer && it.recorded }
        val settled = owing.count { it.settled }
        return when {
            owing.isEmpty() -> SplitRoleStatus("Nobody owes you", StatusTone.NEUTRAL)
            settled == owing.size -> SplitRoleStatus("All settled • $settled of ${owing.size}", StatusTone.DONE)
            else -> SplitRoleStatus(
                "$settled of ${owing.size} settled • ${Money.format(split.totalRemainingMinor)} unpaid",
                if (settled > 0) StatusTone.PROGRESS else StatusTone.PENDING
            )
        }
    }
    // Someone else paid: the only share this app records is Me's, owed back to the payer.
    val me = split.participants.firstOrNull { !it.isPayer && it.recorded }
    return when {
        me == null -> SplitRoleStatus("Not involved", StatusTone.NEUTRAL)
        me.settled -> SplitRoleStatus("Me: Paid back", StatusTone.DONE)
        else -> SplitRoleStatus("Me: Unpaid", StatusTone.PENDING)
    }
}

@Composable
internal fun toneColor(tone: StatusTone): Color = when (tone) {
    StatusTone.DONE -> GreenReceived
    StatusTone.PROGRESS -> MaterialTheme.colorScheme.primary
    StatusTone.PENDING -> RedSpent
    StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * One split in a list, kept compact: title, date, who paid, total, a share icon and a single
 * status line. The full participant and settlement breakdown lives in Split Details (tap the
 * card). Used by Split History and by the Home screen's History mode.
 */
@Composable
fun SplitHistoryCard(split: SplitStatusSummary, onClick: () -> Unit) {
    val roleStatus = splitRoleStatus(split)
    val context = LocalContext.current
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(horizontal = Spacing.internal, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(split.record.description, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(Money.format(split.record.totalMinor), fontWeight = FontWeight.SemiBold)
                IconButton(
                    onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, buildSplitShareText(split))
                        }
                        context.startActivity(android.content.Intent.createChooser(send, "Share split summary"))
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share split summary", modifier = Modifier.size(18.dp))
                }
            }
            Text(
                "${Date(split.record.date).toDisplayString()} • Paid by ${split.record.payerName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                roleStatus.text,
                style = MaterialTheme.typography.bodySmall,
                color = toneColor(roleStatus.tone),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun ParticipantStatusRow(p: SplitParticipantStatus) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            p.name + when {
                p.isPayer -> " (paid)"
                !p.recorded -> " (not tracked)"
                p.settled -> " — Settled"
                p.recoveredMinor > 0L -> " — ${Money.format(p.remainingMinor)} remaining"
                else -> " — Unsettled"
            },
            style = MaterialTheme.typography.bodySmall,
            color = when {
                p.isPayer -> MaterialTheme.colorScheme.onSurface
                !p.recorded -> MaterialTheme.colorScheme.onSurfaceVariant
                p.settled -> GreenReceived
                p.recoveredMinor > 0L -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
        Text(Money.format(p.amountMinor), style = MaterialTheme.typography.bodySmall)
    }
}
