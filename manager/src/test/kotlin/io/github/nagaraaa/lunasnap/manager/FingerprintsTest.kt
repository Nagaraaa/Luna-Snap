package io.github.nagaraaa.lunasnap.manager

import org.junit.Assert.*
import org.junit.Test

class FingerprintsTest {
    @Test fun knownDigestAndUsualFormatting() {
        val digest = Fingerprints.sha256("abc".toByteArray())
        assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", digest)
        assertTrue(Fingerprints.matches(digest.lowercase().chunked(2).joinToString(":"), digest))
    }
    @Test fun noPartialOrMismatchedFingerprint() {
        val digest = Fingerprints.sha256("luna".toByteArray())
        assertFalse(Fingerprints.matches("", digest))
        assertFalse(Fingerprints.matches(digest.dropLast(1), digest))
        assertFalse(Fingerprints.matches("X" + digest.drop(1), digest))
        assertFalse(Fingerprints.matches("0".repeat(64), digest))
    }
}
