package com.rupeetrack.app.ui

import com.rupeetrack.app.ui.theme.CurrencyFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatterTest {

    @Test
    fun `formats zero and small rupee amounts without paise`() {
        assertEquals("₹0", CurrencyFormatter.formatInr(0L))
        assertEquals("₹55", CurrencyFormatter.formatInr(5500L))
        assertEquals("₹999", CurrencyFormatter.formatInr(99900L))
    }

    @Test
    fun `formats Indian 3-2-2 digit grouping without paise`() {
        assertEquals("₹1,250", CurrencyFormatter.formatInr(125000L))
        assertEquals("₹25,000", CurrencyFormatter.formatInr(2500000L))
        assertEquals("₹1,25,000", CurrencyFormatter.formatInr(12500000L))
        assertEquals("₹10,00,000", CurrencyFormatter.formatInr(100000000L))
    }

    @Test
    fun `formats amounts with exact paise when showPaise is true`() {
        assertEquals("₹488.76", CurrencyFormatter.formatInr(48876L, showPaise = true))
        assertEquals("₹92.13", CurrencyFormatter.formatInr(9213L, showPaise = true))
        assertEquals("₹10,206.02", CurrencyFormatter.formatInr(1020602L, showPaise = true))
        assertEquals("₹0.05", CurrencyFormatter.formatInr(5L, showPaise = true))
    }

    @Test
    fun `formats signed debit and credit amounts`() {
        assertEquals("-₹420", CurrencyFormatter.formatInr(42000L, signed = true, isCredit = false))
        assertEquals("+₹10,000", CurrencyFormatter.formatInr(1000000L, signed = true, isCredit = true))
    }

    @Test
    fun `formats negative paise values cleanly`() {
        assertEquals("-₹500", CurrencyFormatter.formatInr(-50000L))
        assertEquals("-₹1,250.50", CurrencyFormatter.formatInr(-125050L, showPaise = true))
    }

    @Test
    fun `formats percentage values`() {
        assertEquals("13%", CurrencyFormatter.formatPercent(13))
        assertEquals("0%", CurrencyFormatter.formatPercent(0))
        assertEquals("100%", CurrencyFormatter.formatPercent(100))
    }
}
