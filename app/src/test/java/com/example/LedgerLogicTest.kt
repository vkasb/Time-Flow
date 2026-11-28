package com.example

import com.example.data.LedgerPartyEntity
import com.example.util.CompoundingFrequency
import com.example.util.CurrencyUtils
import com.example.util.InterestCalculator
import com.example.util.InterestPeriodUnit
import com.example.util.WhatsAppHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerLogicTest {

    @Test
    fun simpleInterest_calculatesAccurately() {
        val result = InterestCalculator.calculateSimpleInterest(
            principal = 10000.0,
            annualRatePercent = 12.0,
            duration = 6.0,
            unit = InterestPeriodUnit.MONTHS
        )
        assertEquals(600.0, result.interest, 0.01)
        assertEquals(10600.0, result.totalAmount, 0.01)
    }

    @Test
    fun compoundInterest_quarterly_calculatesAccurately() {
        val result = InterestCalculator.calculateCompoundInterest(
            principal = 10000.0,
            annualRatePercent = 12.0,
            duration = 1.0,
            unit = InterestPeriodUnit.YEARS,
            frequency = CompoundingFrequency.QUARTERLY
        )
        assertEquals(1255.09, result.interest, 0.1)
        assertEquals(11255.09, result.totalAmount, 0.1)
    }

    @Test
    fun whatsappPhoneNormalization_prependsIndiaCode() {
        assertEquals("919876543210", WhatsAppHelper.normalizePhoneForWhatsApp("98765 43210"))
        assertEquals("919876543210", WhatsAppHelper.normalizePhoneForWhatsApp("09876543210"))
    }

    @Test
    fun partyBalanceMessage_includesRupeesAndName() {
        val party = LedgerPartyEntity(name = "Ramesh", phone = "9876543210")
        val msg = WhatsAppHelper.buildPartyBalanceMessage(party, 1500.0)
        assertTrue(msg.contains("Ramesh"))
        assertTrue(msg.contains("1,500"))
    }

    @Test
    fun currencyFormat_usesIndianCommas() {
        assertEquals("₹1,25,000", CurrencyUtils.formatRupees(125000.0))
    }
}
