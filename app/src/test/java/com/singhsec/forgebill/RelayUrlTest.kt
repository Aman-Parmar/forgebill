package com.singhsec.forgebill

import com.singhsec.forgebill.data.DEFAULT_PAYMENT_RELAY_URL
import com.singhsec.forgebill.data.effectiveRelayUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class RelayUrlTest {
    @Test fun releaseAlwaysUsesProductionRelay() {
        assertEquals(DEFAULT_PAYMENT_RELAY_URL, effectiveRelayUrl("https://evil.example", false))
        assertEquals(DEFAULT_PAYMENT_RELAY_URL, effectiveRelayUrl(null, false))
    }
    @Test fun debugMayOverrideForTesting() {
        assertEquals("https://relay.example.workers.dev",
            effectiveRelayUrl("https://relay.example.workers.dev", true))
        assertEquals(DEFAULT_PAYMENT_RELAY_URL, effectiveRelayUrl("  ", true))
    }
}
