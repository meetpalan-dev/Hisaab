package com.palan.hisaab.util

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

/** One payment from a Google Pay statement. [externalId] is "gpay:" + its UPI transaction id, unique per payment. */
data class UpiEntry(
    val externalId: String,
    val received: Boolean,
    val counterparty: String,
    val amountMinor: Long,
    val dateMillis: Long,
    /** "<provider>:<phone>" of the statement this came from (see [upiSourceKey]); blank if unknown. */
    val source: String = ""
)

/** [isGpayStatement] is false when the text doesn't look like one at all; [unreadable] counts dated entries that were left out because a field couldn't be read. */
data class GpayParseResult(
    val entries: List<UpiEntry>,
    val unreadable: Int,
    val isGpayStatement: Boolean,
    /** The phone number printed at the top of the statement, if found. */
    val identifier: String? = null,
    val email: String? = null
) {
    /** Where these payments come from, e.g. "gpay:7567740067". */
    val sourceKey: String get() = upiSourceKey(UpiProvider.GPAY, identifier)
}

/** Pulls the text out of a PDF the user shared. Runs off the main thread. */
suspend fun extractPdfText(context: Context, uri: Uri): String = withContext(Dispatchers.Default) {
    PDFBoxResourceLoader.init(context.applicationContext)
    val input = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file")
    input.use { stream ->
        PDDocument.load(stream).use { doc -> PDFTextStripper().getText(doc) }
    }
}

private val HEADER_ID = Regex("""(\+?\d{10,13})\s*,\s*([\w.+-]+@[\w.-]+\.\w+)""")
private val ENTRY_START = Regex("""\d{2} [A-Z][a-z]{2}, \d{4}""")
private val TIME = Regex("""(\d{1,2}:\d{2})\s?([AP]M)""")
private val UPI_ID = Regex("""UPI Transaction ID:\s*(\d{6,})""")
private val PARTY = Regex("""\b(Paid to|Received from)[ \t]+([^\r\n]*)""")
private val AMOUNT = Regex("""[₹\u20B9]\s*([\d,]+(?:\.\d{1,2})?)""")

/**
 * Parses the text of a Google Pay "Transaction statement" PDF.
 *
 * Each payment starts at its date ("08 Jun, 2026"); everything up to the next date belongs to it,
 * and its fields are found by pattern rather than by line position, so it works whether the PDF
 * text comes out one field per line or several to a line. "Paid to X" is Spent and "Received from
 * X" is Received (the bank line that follows the id also begins "Paid to", so only the first such
 * phrase is used). Amounts are rupees converted exactly to paise. A payment appearing twice in the
 * text (same UPI id) is kept once.
 */
fun parseGpayStatement(text: String): GpayParseResult {
    if (!text.contains("UPI Transaction ID")) return GpayParseResult(emptyList(), 0, false)
    // The statement's header names the holder: "7567740067, someone@gmail.com".
    val header = HEADER_ID.find(text.take(2000))
    val identifier = header?.groupValues?.get(1)?.filter { it.isDigit() }?.takeLast(10)
    val email = header?.groupValues?.get(2)
    val sourceKey = upiSourceKey(UpiProvider.GPAY, identifier)
    val starts = ENTRY_START.findAll(text).map { it.range.first }.toList()
    val format = SimpleDateFormat("dd MMM, yyyy hh:mm a", Locale.ENGLISH).apply { isLenient = false }
    val seen = LinkedHashMap<String, UpiEntry>()
    var unreadable = 0
    starts.forEachIndexed { i, start ->
        val chunk = text.substring(start, starts.getOrNull(i + 1) ?: text.length)
        val date = ENTRY_START.find(chunk)?.value
        val time = TIME.find(chunk)
        val id = UPI_ID.find(chunk)?.groupValues?.get(1)
        val party = PARTY.find(chunk)
        val amount = AMOUNT.find(chunk)?.groupValues?.get(1)
        val millis = if (date != null && time != null) {
            runCatching { format.parse("$date ${time.groupValues[1]} ${time.groupValues[2]}")?.time }.getOrNull()
        } else null
        val amountMinor = amount?.let {
            runCatching { BigDecimal(it.replace(",", "")).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong() }.getOrNull()
        }
        if (id == null || party == null || millis == null || amountMinor == null || amountMinor <= 0L) {
            unreadable++
            return@forEachIndexed
        }
        // The name runs to the end of its line; if the PDF put the amount or id on the same line, cut it off there.
        val name = party.groupValues[2]
            .substringBefore("₹").substringBefore("\u20B9").substringBefore("UPI Transaction ID")
            .replace(Regex("""[\p{Cntrl}\uFFFD]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { "Unknown" }
        val key = "gpay:$id"
        if (key !in seen) {
            seen[key] = UpiEntry(key, party.groupValues[1] == "Received from", name, amountMinor, millis, sourceKey)
        }
    }
    return GpayParseResult(seen.values.toList(), unreadable, true, identifier, email)
}
