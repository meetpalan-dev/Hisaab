package com.palan.hisaab.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.palan.hisaab.data.entity.Transaction
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.theme.GreenReceived
import com.palan.hisaab.ui.theme.RedSpent

/**
 * A category's look: its own icon and colour, so categories read at a glance. The colours are
 * semantic (food is always orange, medical always red…), drawn as a soft tint behind a solid icon,
 * so they stay legible on Light, Dark, every accent and Material You surfaces alike.
 */
class CategoryStyle(val name: String, val icon: ImageVector, val color: Color)

/** The categories offered in the picker, in display order. Transactions store just the name. */
val CATEGORY_STYLES: List<CategoryStyle> = listOf(
    CategoryStyle("Others", Icons.Filled.MoreHoriz, Color(0xFF90A4AE)),
    CategoryStyle("Food and Dining", Icons.Filled.Restaurant, Color(0xFFFF9800)),
    CategoryStyle("Shopping", Icons.Filled.ShoppingCart, Color(0xFF29B6F6)),
    CategoryStyle("Travelling", Icons.Filled.Flight, Color(0xFF9575CD)),
    CategoryStyle("Entertainment", Icons.Filled.SportsEsports, Color(0xFF66BB6A)),
    CategoryStyle("Medical", Icons.Filled.LocalHospital, Color(0xFFEF5350)),
    CategoryStyle("Personal Care", Icons.Filled.Spa, Color(0xFFFF8A65)),
    CategoryStyle("Education", Icons.Filled.School, Color(0xFFAB47BC)),
    CategoryStyle("Bills and Utilities", Icons.Filled.Receipt, Color(0xFFEC407A)),
    CategoryStyle("Investments", Icons.AutoMirrored.Filled.TrendingUp, Color(0xFF9CCC65)),
    CategoryStyle("Rent", Icons.Filled.Home, Color(0xFF4DB6AC)),
    CategoryStyle("Taxes", Icons.Filled.AccountBalance, Color(0xFFBCAAA4)),
    CategoryStyle("Insurance", Icons.Filled.Shield, Color(0xFF5C6BC0)),
    CategoryStyle("Gifts and Donation", Icons.Filled.CardGiftcard, Color(0xFF26C6DA))
)

// Categories saved by earlier versions of the app (free-text chips) keep working: each maps to a
// style so old transactions get an icon too, without rewriting any stored data.
private val LEGACY_STYLES: Map<String, CategoryStyle> = mapOf(
    "food" to CATEGORY_STYLES[1],
    "travel" to CATEGORY_STYLES[3],
    "bills" to CATEGORY_STYLES[8],
    "other" to CATEGORY_STYLES[0],
    "payment" to CategoryStyle("Payment", Icons.Filled.CreditCard, Color(0xFF78909C)),
    "recharge" to CategoryStyle("Recharge", Icons.Filled.PhoneAndroid, Color(0xFF42A5F5)),
    "loan" to CategoryStyle("Loan", Icons.Filled.AccountBalanceWallet, Color(0xFFFFCA28))
)

/** The style for a stored category name (case-insensitive, legacy names included); a free-text name that matches nothing gets the neutral "Others" look. Null when there's no category. */
fun categoryStyleFor(name: String?): CategoryStyle? {
    val key = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    CATEGORY_STYLES.firstOrNull { it.name.equals(key, ignoreCase = true) }?.let { return it }
    LEGACY_STYLES[key.lowercase()]?.let { return it }
    return CategoryStyle(key, CATEGORY_STYLES[0].icon, CATEGORY_STYLES[0].color)
}

/** A round, softly tinted badge holding [icon] in [color]. */
@Composable
fun CategoryBadge(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

/**
 * The leading icon of a transaction row. With a category (and categories shown) it's that
 * category's icon; otherwise it says what kind of entry it is — Received arrives (↓, green), Spent
 * leaves (↑, red), loans swap, repayments loop back. [dimmed] softens it for cleared rows.
 */
@Composable
fun TransactionLeadingIcon(transaction: Transaction, showCategory: Boolean, dimmed: Boolean = false, size: Dp = 40.dp) {
    val style = if (showCategory) categoryStyleFor(transaction.category) else null
    val (icon, color) = when {
        style != null -> style.icon to style.color
        transaction.isRepayment -> Icons.Filled.Replay to MaterialTheme.colorScheme.primary
        transaction.isLoan -> Icons.Filled.SwapHoriz to MaterialTheme.colorScheme.primary
        transaction.type == TransactionType.RECEIVED -> Icons.Filled.ArrowDownward to GreenReceived
        else -> Icons.Filled.ArrowUpward to RedSpent
    }
    CategoryBadge(icon, color, modifier = Modifier.alpha(if (dimmed) 0.5f else 1f), size = size)
}
