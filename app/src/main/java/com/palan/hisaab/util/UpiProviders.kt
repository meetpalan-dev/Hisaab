package com.palan.hisaab.util

import androidx.annotation.DrawableRes
import com.palan.hisaab.R

/**
 * The UPI apps whose statements can be imported. Each imported payment records its source as
 * "<provider>:<identifier>" (identifier = the statement holder's phone number), so one UPI account
 * can hold several apps and several phone numbers side by side. More providers (PhonePe, BharatPe)
 * plug in here with their own statement reader.
 */
enum class UpiProvider(val key: String, val label: String, @DrawableRes val iconRes: Int) {
    GPAY("gpay", "Google Pay", R.drawable.ic_gpay)
}

fun upiSourceKey(provider: UpiProvider, identifier: String?): String = "${provider.key}:${identifier.orEmpty()}"

fun upiProviderOf(sourceKey: String?): UpiProvider? =
    UpiProvider.entries.firstOrNull { sourceKey?.startsWith(it.key + ":") == true }

fun upiIdentifierOf(sourceKey: String?): String = sourceKey?.substringAfter(':', "").orEmpty()

/** "Google Pay • 7567740067", or just "Google Pay" when the number isn't known. */
fun upiSourceLabel(sourceKey: String?): String {
    val provider = upiProviderOf(sourceKey)?.label ?: "UPI"
    val id = upiIdentifierOf(sourceKey)
    return if (id.isBlank()) provider else "$provider • $id"
}
