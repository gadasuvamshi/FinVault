package com.finvault.app

import com.finvault.app.data.Categories
import com.finvault.app.data.Direction
import com.finvault.app.sms.BillParser
import com.finvault.app.sms.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {

    private val ts = 1_733_000_000_000L

    @Test
    fun parsesUpiDebit() {
        val body = "Rs 1,250.00 debited from a/c XX1234 on 05-Dec towards UPI to SWIGGY. Ref 412345678901. Avl Bal Rs 10,000"
        val tx = SmsParser.parse("VM-HDFCBK", body, ts)
        assertNotNull(tx)
        assertEquals(Direction.DEBIT, tx!!.direction)
        assertEquals(1250.0, tx.amount, 0.001)
        assertEquals(Categories.FOOD, tx.category)
        assertTrue(tx.account?.contains("1234") == true)
    }

    @Test
    fun parsesSalaryCredit() {
        val body = "INR 45,000 credited to your account XX9876 - SALARY for Nov. Avl bal 60,000"
        val tx = SmsParser.parse("AD-SBIINB", body, ts)
        assertNotNull(tx)
        assertEquals(Direction.CREDIT, tx!!.direction)
        assertEquals(45000.0, tx.amount, 0.001)
        assertEquals(Categories.INCOME, tx.category)
    }

    @Test
    fun ignoresOtp() {
        val body = "123456 is your OTP for transaction of Rs 500. Do not share with anyone."
        assertNull(SmsParser.parse("VK-ICICIB", body, ts))
    }

    @Test
    fun ignoresCollectRequest() {
        val body = "You have a collect request of Rs 500 from john@upi. Approve in your UPI app."
        assertNull(SmsParser.parse("VM-PAYTM", body, ts))
    }

    @Test
    fun sameMessageDedupesToSameKey() {
        val body = "Rs 200 debited from a/c XX1111 to AMAZON"
        val a = SmsParser.parse("VM-HDFCBK", body, ts)
        val b = SmsParser.parse("VM-HDFCBK", body, ts)
        assertEquals(a?.dedupeKey, b?.dedupeKey)
    }

    @Test
    fun parsesSbiUpiDebitWithoutCurrencyWord() {
        // SBI UPI debits often omit "Rs" before the amount.
        val body = "Dear UPI user A/C X1234 debited by 500.0 on date 05Dec24 trf to KIRANA STORE Refno 412345678901. If not u? call 1800. -SBI"
        val tx = SmsParser.parse("CP-SBIUPI", body, ts)
        assertNotNull(tx)
        assertEquals(Direction.DEBIT, tx!!.direction)
        assertEquals(500.0, tx.amount, 0.001)
    }

    @Test
    fun coopBankDebitPrefersDebitWhenBothVerbsPresent() {
        val body = "Your a/c XX4321 is debited Rs 1500 and credited to BENEFICIARY on 04-12-2024. -DCCB"
        val tx = SmsParser.parse("AX-DCCBXX", body, ts)
        assertNotNull(tx)
        assertEquals(Direction.DEBIT, tx!!.direction)
        assertEquals(1500.0, tx.amount, 0.001)
    }

    @Test
    fun payLaterCreditIsSpendNotIncome() {
        val body = "Thank you for availing Pay Later credit of Rs299.0. For more info click http://x -axio"
        val tx = SmsParser.parse("VM-AXIOXX", body, ts)
        assertNotNull(tx)
        assertEquals(Direction.DEBIT, tx!!.direction)
        assertEquals(299.0, tx.amount, 0.001)
    }

    @Test
    fun statementSummaryIsNotATransaction() {
        val body = "Your Slice bill: Total amount due Rs 2,340, due on 05-01-2026. Pay now."
        assertNull(SmsParser.parse("AX-SLICE", body, ts))
    }

    @Test
    fun detectsSliceBillWithCorrectDueDay() {
        val body = "Your Slice bill of Rs 2,340 is generated. Total amount due Rs 2,340, due on 05-01-2026. Pay now."
        val bill = BillParser.parse("AX-SLICE", body, ts)
        assertNotNull(bill)
        assertEquals("Slice", bill!!.issuer)
        assertEquals(2340.0, bill.amount, 0.001)
        assertEquals(5, bill.dueDayOfMonth)
    }
}
