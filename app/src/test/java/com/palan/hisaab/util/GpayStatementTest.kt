package com.palan.hisaab.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Parsing the text of a Google Pay "Transaction statement" PDF into UPI entries. */
class GpayStatementTest {

    private val lineText = """
        Transaction statement
        7567740067, meetsince2003@gmail.com
        Transaction statement period
        01 June 2026 - 30 November 2026
        Sent
        ₹46,042.33
        Received
        ₹42,573.01
        Date & time Transaction details Amount
        08 Jun, 2026
        12:59 PM
        Paid to palan rudra
        UPI Transaction ID: 124398104637
        Paid by Bank of Baroda 2190
        ₹600
        25 Jun, 2026
        08:21 PM
        Received from PALAN MEET NILESHBHAI
        UPI Transaction ID: 654228926231
        Paid to Bank of Baroda 2190
        ₹200
        Note: This statement reflects payments made by you on the Google Pay app.
        Page 3 of 12
        Date & time Transaction details Amount
        13 Jul, 2026
        07:47 PM
        Received from DECFIN TECH PRIVATE LIMITED
        UPI Transaction ID: 619422056184
        Paid to Bank of Baroda 2190
        ₹0.01
        24 Jun, 2026
        12:15 PM
        Paid to LEVIN FINTECH PRIVATE LIMITED VRIC SKRR11458
        UPI Transaction ID: 125226638952
        Paid by Bank of Baroda 2190
        ₹12,365
        27 Nov, 2026
        12:03 AM
        Paid to Birr Rathore
        UPI Transaction ID: 133397347862
        Paid by Bank of Baroda 2190
        ₹173.33
    """.trimIndent()

    @Test
    fun parsesPaidAndReceivedWithExactAmounts() {
        val result = parseGpayStatement(lineText)
        assertTrue(result.isGpayStatement)
        assertEquals(0, result.unreadable)
        assertEquals(5, result.entries.size)
        // The holder's number comes from the statement header and tags every payment.
        assertEquals("7567740067", result.identifier)
        assertEquals("gpay:7567740067", result.sourceKey)
        assertTrue(result.entries.all { it.source == "gpay:7567740067" })

        val first = result.entries[0]
        assertEquals("gpay:124398104637", first.externalId)
        assertFalse(first.received)
        assertEquals("palan rudra", first.counterparty)
        assertEquals(60_000L, first.amountMinor)
        val cal = Calendar.getInstance().apply { timeInMillis = first.dateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.JUNE, cal.get(Calendar.MONTH))
        assertEquals(8, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, cal.get(Calendar.MINUTE))

        // The bank line after the id also starts "Paid to" — it must not be mistaken for the counterparty.
        val received = result.entries[1]
        assertTrue(received.received)
        assertEquals("PALAN MEET NILESHBHAI", received.counterparty)
        assertEquals(20_000L, received.amountMinor)

        assertEquals(1L, result.entries[2].amountMinor)            // ₹0.01
        assertEquals(1_236_500L, result.entries[3].amountMinor)    // ₹12,365
        assertEquals(17_333L, result.entries[4].amountMinor)       // ₹173.33
    }

    @Test
    fun parsesWhenSeveralFieldsShareALine() {
        val merged = """
            UPI Transaction ID
            08 Jun, 2026 Paid to palan rudra ₹600
            12:59 PM UPI Transaction ID: 124398104637
            Paid by Bank of Baroda 2190
            25 Jun, 2026 Received from PALAN MEET NILESHBHAI ₹200
            08:21 PM UPI Transaction ID: 654228926231
            Paid to Bank of Baroda 2190
        """.trimIndent()
        val result = parseGpayStatement(merged)
        assertEquals(2, result.entries.size)
        assertEquals("palan rudra", result.entries[0].counterparty)
        assertEquals(60_000L, result.entries[0].amountMinor)
        assertTrue(result.entries[1].received)
        assertEquals("PALAN MEET NILESHBHAI", result.entries[1].counterparty)
    }

    @Test
    fun aPaymentRepeatedInTheTextIsKeptOnce_andNonStatementsAreRejected() {
        val twice = lineText + "\n" + lineText.substringAfter("Date & time Transaction details Amount\n").substringBefore("25 Jun")
        assertEquals(5, parseGpayStatement(twice).entries.size)

        val other = parseGpayStatement("Just some other PDF about invoices")
        assertFalse(other.isGpayStatement)
        assertTrue(other.entries.isEmpty())
    }

    @Test
    fun anEntryMissingAFieldIsCountedNotGuessed() {
        val broken = """
            UPI Transaction ID
            08 Jun, 2026
            12:59 PM
            Paid to someone
            UPI Transaction ID: 124398104637
        """.trimIndent() // no amount
        val result = parseGpayStatement(broken)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.unreadable)
    }
}
