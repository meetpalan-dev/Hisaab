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
            "Every person or business gets their own account — Rudra, Anjar Fashion, Cash… Each keeps its own transactions and balance, so you can run many hisabs at once.",
            "\"Me\" is your personal hisab for your own spending and income. It's always there and can't be deleted.",
            "Tap New Transaction on the home screen: choose an existing account, or just type a new name and it's created with the entry. You can pick a contact for the name and number. Give any account a photo by tapping its picture in New/Edit Account; a contact's photo comes along when the phone allows it. (To create an account with a starting balance, use ⋮ → New Account.)"
        )
    ),
    GuidePage(
        Icons.Filled.Receipt, "Record Received and Spent",
        listOf(
            "Open an account and tap + . Choose Received (money or value that came to you) or Spent (what went out), then add the amount and a description.",
            "Optional: a date and a category. Categories have their own colour and icon so you can spot them at a glance.",
            "Got a bill in your hand? Attach a photo and save it with no details — the entry shows \"Details pending\" and you fill it in later. If you've connected Claude or ChatGPT in Settings, it can read the bill for you.",
            "Tap any entry to edit it. In the same window you can star it, pin it to the top, archive it or delete it. You can star and pin a new entry before saving, too."
        )
    ),
    GuidePage(
        Icons.Filled.DoneAll, "Settling up",
        listOf(
            "Active shows what's still outstanding; Cleared shows what's settled. The small history button beside them shows everything.",
            "Mark as Settled (in an entry's edit window) clears a single item. Restore brings it back to Active."
        )
    ),
    GuidePage(
        Icons.Filled.SwapHoriz, "Swipe gestures",
        listOf(
            "Inside an account, drag an entry sideways. Left to right means dragging it toward the right edge; right to left means toward the left edge. A coloured label shows what will happen — let go past the halfway point and it runs.",
            "Out of the box: in Active, left to right settles the entry. In Cleared, right to left restores it. All has no swipes until you assign some.",
            "You can change both directions separately for Active, All and Cleared in Settings → Transactions → Swipes. The choices are Settle, Restore, Star, Pin, Archive and Delete (Delete always asks first).",
            "After a swipe, Undo appears for a moment. Settle and Restore only apply where they make sense — a cleared entry can't be settled again. Archive just hides an entry from the lists; it still counts in the balance and is under ⋮ → Archived transactions."
        )
    ),
    GuidePage(
        Icons.AutoMirrored.Filled.CallSplit, "Split an expense",
        listOf(
            "Tap Split Expense, enter the total, pick who paid and who shared — typed names, existing accounts or phone contacts. Split evenly, by amount, by percent or by shares.",
            "If you paid, the split tracks who still owes you (\"2 of 4 settled\"). If someone else paid, it simply shows whether you've paid them back.",
            "Open a split from the History button on Home to see details, share a summary, edit it, or delete it."
        )
    ),
    GuidePage(
        Icons.Filled.TouchApp, "Shortcuts worth knowing",
        listOf(
            "Long-press an account on Home, or a transaction inside an account, to select several: pin, delete, or share just those. Tap a date heading to select that whole day or month.",
            "The star at the top of an account shows your starred entries. The history button on Home lists every transaction or split across all accounts, newest first. There, swipe a row right to edit it and left to delete it — you can change both in Settings → History and Splits.",
            "The message button sends an account's summary by SMS or WhatsApp, already filled in. Share also gives you text, PDF, image, Excel or JSON.",
            "Swipe actions are yours to change in Settings → Transactions, separately for Active, All and Cleared."
        )
    ),
    GuidePage(
        Icons.Filled.Backup, "Your data stays on your phone",
        listOf(
            "Everything is stored on this device only. There's no account and no cloud. Bill photos are stored here too, and are not included in backups yet.",
            "In Settings, use Backup to save a copy and Restore to bring it back — do this before changing phones.",
            "One Import button (⋮ on Home) handles everything: pick a Hisaab backup or account (JSON), an Excel export, a shared Hisab text file or a Google Pay statement PDF and the app works out which it is. If an account name already exists you can merge it or keep it separate. Long-press accounts, then Select all and Share to send as many as you like.",
            "Google Pay history: in Google Pay, choose a statement period and share the PDF to Hisaab. Every payment goes into a \"UPI\" account (paid = Spent, received = Received). Share it again any time — payments already imported are skipped, never duplicated. The UPI account shows one round icon per app and number (tap to filter) and has its own Import button; other phones you import appear as extra icons beside the first.",
            "You can reopen this guide any time from Settings → How to use Hisaab."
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
