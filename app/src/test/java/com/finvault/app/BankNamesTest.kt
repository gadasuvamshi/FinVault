package com.finvault.app

import com.finvault.app.data.BankNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankNamesTest {

    @Test
    fun detectsHdfcFromDebitSms() {
        val body = "Sent Rs.70.00 From HDFC Bank A/C *1181 To S G AGRAWAL On 04/12/26 Ref 181597350264"
        assertEquals("HDFC", BankNames.detect(body))
    }

    @Test
    fun detectsHdfcFromCreditSms() {
        val body = "Rs.30.00 credited to HDFC Bank A/c XX1181 on 05-12-26 from VPA dasu@axl"
        assertEquals("HDFC", BankNames.detect(body))
    }

    @Test
    fun detectsAxisFromSms() {
        val body = "INR 10.00 credited A/c no. XX9932 05-12-26 UPI/P2A/959941437004/Gadasu K/SBIN/Paym - Axis Bank"
        // "sbin" appears in the UPI handle but "axis bank" is the account's bank — the
        // detector should not mis-read the counterparty's bank from the UPI string.
        assertEquals("Axis", BankNames.detect(body))
    }

    @Test
    fun detectsSbiFromTrailer() {
        val body = "Dear UPI user A/C X1234 debited by 500.0 trf to KIRANA STORE Refno 412345678901. -SBI"
        assertEquals("SBI", BankNames.detect(body))
    }

    @Test
    fun unknownBankReturnsNull() {
        assertNull(BankNames.detect("Your payment of Rs 100 was successful."))
    }
}
