package com.singhsec.forgebill

import com.singhsec.forgebill.ui.PAYMENT_METHODS
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualPaymentTest {
    @Test fun manualMethodsCoverCommonRails() {
        for (m in listOf("Zelle", "Venmo", "Cash App", "Check", "Cash"))
            assertTrue("$m missing", m in PAYMENT_METHODS)
    }
}
