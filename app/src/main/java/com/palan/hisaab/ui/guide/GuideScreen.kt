package com.palan.hisaab.ui.guide

import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.palan.hisaab.ui.common.CategoryBadge
import kotlinx.coroutines.launch

private class GuidePage(val icon: ImageVector, val title: String, val points: List<String>)

private val GUIDE_PAGES = listOf(
    GuidePage(
        Icons.Filled.Groups, "One hisab per person",
        listOf(
            "Every person or business gets their own account, like Rudra, Anjar Fashion or Cash. Each has its own entries and balance.",
            "Me is your personal hisab for your own spending and income. It's always there and can't be deleted.",
            "Tap New Transaction on Home and pick an account, or type a new name to create one on the spot. You can pick a contact too, and their photo comes along. For a starting balance, use New Account in the menu."
        )
    ),
    GuidePage(
        Icons.Filled.Receipt, "Add Received and Spent",
        listOf(
            "Open an account and tap +. Choose Received or Spent, then fill in the amount and what it was for.",
            "A date and a category are optional. Each category has its own colour and icon.",
            "Have a bill? Snap it and save with no details. It shows as Details pending until you fill it in. If you set up the bill reader in Settings, it can fill in the amount, shop and date for you to check.",
            "Tap any entry to edit it. You can star it, pin it to the top, archive it or delete it from there."
        )
    ),
    GuidePage(
        Icons.Filled.DoneAll, "Settling up",
        listOf(
            "Active is what's still open. Cleared is what's done. The small button next to them shows everything.",
            "Mark an entry as settled from its edit window. Restore puts it back in Active."
        )
    ),
    GuidePage(
        Icons.Filled.SwapHoriz, "Swipe gestures",
        listOf(
            "Drag an entry to the right or to the left. A coloured label shows what will happen, and it runs when you let go past halfway.",
            "To start with, swiping right in Active settles an entry, and swiping left in Cleared restores it.",
            "Change both directions for Active, All and Cleared in Settings, under Transactions. You can pick Settle, Restore, Star, Pin, Archive or Delete. Delete always asks first.",
            "Undo shows up briefly after a swipe. Archive hides an entry from the lists but keeps it in the balance. Find it under Archived in the menu."
        )
    ),
    GuidePage(
        Icons.AutoMirrored.Filled.CallSplit, "Split an expense",
        listOf(
            "Tap Split Expense, enter the total, say who paid and who shared. Split evenly, by amount, by percent or by shares.",
            "If you paid, it shows how many people have paid you back. If someone else paid, it shows whether you've paid them.",
            "Open the History button on Home to see all splits, share one, edit it or delete it."
        )
    ),
    GuidePage(
        Icons.Filled.TouchApp, "Handy shortcuts",
        listOf(
            "Long-press an account on Home, or an entry inside an account, to select several. Then pin, delete, share or select all. While selecting, tap a date heading to pick that whole group.",
            "The star at the top of an account shows only starred entries.",
            "The History button on Home lists every entry or split across all accounts, newest first. Swipe right to edit and left to delete. Change these in Settings, under History and Splits.",
            "The message button sends an account's summary by SMS or WhatsApp. Share also gives you text, PDF, image, Excel or JSON."
        )
    ),
    GuidePage(
        Icons.Filled.Backup, "Your data stays with you",
        listOf(
            "Everything is stored on this phone. There's no sign-up and no cloud. Bill and account photos stay here too and aren't part of backups yet.",
            "Settings has Export backup. Use it before you change phones.",
            "Import (in the menu on Home) takes a backup, an Excel export, a shared Hisab text or a Google Pay statement PDF and works out which it is.",
            "For Google Pay, choose a statement period in the app and share the PDF to Hisaab. Payments go into your UPI account, and importing the same statement again never adds them twice. Each Google Pay number gets its own icon there.",
            "You can open this guide again from Settings, under Help."
        )
    )
)


/**
 * A short swipeable walkthrough of how Hisaab works. Shown once on first launch and reachable any
 * time from Settings. [onFinish] fires on Skip, on the last page's button, and on Back.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun GuideScreen(onFinish: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { GUIDE_PAGES.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == GUIDE_PAGES.lastIndex
    androidx.activity.compose.BackHandler(onBack = onFinish)

    Scaffold { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFinish) { Text(if (isLast) "Close" else "Skip") }
            }
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
                val page = GUIDE_PAGES[index]
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(16.dp))
                    CategoryBadge(page.icon, MaterialTheme.colorScheme.primary, size = 88.dp)
                    Spacer(Modifier.height(24.dp))
                    Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    page.points.forEach { point ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Box(
                                modifier = Modifier.padding(top = 8.dp, end = 12.dp).size(6.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(point, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                repeat(GUIDE_PAGES.size) { i ->
                    val selected = pagerState.currentPage == i
                    Box(
                        modifier = Modifier.padding(horizontal = 3.dp).height(8.dp).width(if (selected) 22.dp else 8.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
            Button(
                onClick = {
                    if (isLast) onFinish() else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).height(52.dp)
            ) { Text(if (isLast) "Get started" else "Next", fontWeight = FontWeight.SemiBold) }
        }
    }
}
