package com.singhsec.forgebill

import com.singhsec.forgebill.core.Entitlements
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementsTest {
    @Test fun freeLimits() {
        assertTrue(Entitlements.canCreateInvoice(false, 2))
        assertFalse(Entitlements.canCreateInvoice(false, 3))
        assertTrue(Entitlements.canCreateInvoice(true, 100))
        assertTrue(Entitlements.canAddClient(false, 4))
        assertFalse(Entitlements.canAddClient(false, 5))
        assertTrue(Entitlements.canUseTemplate(false, 0))
        assertFalse(Entitlements.canUseTemplate(false, 1))
        assertTrue(Entitlements.canUseTemplate(true, 2))
    }
}
