package com.moovar.android.core.network.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun isNewerVersion_standardAndPrefixedVersions() {
        assertTrue(VersionComparator.isNewerVersion("1.2", "1.1"))
        assertTrue(VersionComparator.isNewerVersion("v1.2", "1.1"))
        assertTrue(VersionComparator.isNewerVersion("V2.0.0", "1.9.9"))
        assertTrue(VersionComparator.isNewerVersion("1.2.1", "1.2"))
        assertTrue(VersionComparator.isNewerVersion("1.10", "1.2"))
    }

    @Test
    fun isNewerVersion_equalOrOlderVersions_returnsFalse() {
        assertFalse(VersionComparator.isNewerVersion("1.2", "1.2"))
        assertFalse(VersionComparator.isNewerVersion("v1.2.0", "1.2"))
        assertFalse(VersionComparator.isNewerVersion("1.1", "1.2"))
        assertFalse(VersionComparator.isNewerVersion("1.1.9", "1.2.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0+build1", "1.2.0"))
    }

    @Test
    fun isNewerVersion_prereleaseVsStable() {
        assertTrue(VersionComparator.isNewerVersion("1.2.0", "1.2.0-beta.1"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-beta.1", "1.2.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-alpha.1", "1.2.0-beta.1"))
    }

    @Test
    fun isNewerVersion_malformedInputs_returnsFalse() {
        assertFalse(VersionComparator.isNewerVersion("", "1.1"))
        assertFalse(VersionComparator.isNewerVersion("1.2", ""))
        assertFalse(VersionComparator.isNewerVersion("latest", "1.1"))
        assertFalse(VersionComparator.isNewerVersion("1.2.x", "1.1"))
        assertFalse(VersionComparator.isNewerVersion("v-beta", "1.1"))
    }
}
