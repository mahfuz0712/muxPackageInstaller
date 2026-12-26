package com.mux.packageinstaller.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallCoreTest {
    private val device = DeviceFacts(sdk = 34, abis = listOf("arm64-v8a", "armeabi-v7a"))
    private fun apk(
        minSdk: Int = 24, targetSdk: Int = 34, abis: Set<String> = emptySet(), code: Long = 2,
        installed: Long? = null, signature: SignatureState = SignatureState.NOT_INSTALLED, split: Boolean = false,
    ) = ApkFacts(minSdk, targetSdk, abis, emptyList(), split, code, installed, signature)

    @Test fun versionRelations() {
        assertEquals(Relation.NEW, relationOf(1, null))
        assertEquals(Relation.UPDATE, relationOf(3, 2))
        assertEquals(Relation.REINSTALL, relationOf(2, 2))
        assertEquals(Relation.DOWNGRADE, relationOf(1, 2))
    }

    @Test fun compatibleApkHasNoBlockers() {
        val result = assess(apk(abis = setOf("armeabi-v7a")), device)
        assertTrue(result.blockers.isEmpty())
        assertTrue(result.deviceSupported)
    }

    @Test fun deviceProblemsBlock() {
        listOf(apk(minSdk = 35), apk(abis = setOf("x86")), apk(targetSdk = 22)).forEach {
            val result = assess(it, device)
            assertFalse(result.deviceSupported)
            assertEquals(1, result.blockers.size)
        }
    }

    @Test fun downgradeMismatchAndSplitBlockButDeviceStaysSupported() {
        listOf(
            apk(code = 1, installed = 2, signature = SignatureState.MATCH),
            apk(installed = 1, signature = SignatureState.MISMATCH),
            apk(split = true),
        ).forEach {
            val result = assess(it, device)
            assertTrue(result.deviceSupported)
            assertEquals(1, result.blockers.size)
        }
    }

    @Test fun signerComparison() {
        assertEquals(SignatureState.NOT_INSTALLED, compareSigners(null, setOf("a"), setOf("a")))
        assertEquals(SignatureState.MATCH, compareSigners(setOf("a"), setOf("a"), setOf("a")))
        assertEquals(SignatureState.MATCH, compareSigners(setOf("a"), setOf("b"), setOf("a", "b")))
        assertEquals(SignatureState.MISMATCH, compareSigners(setOf("a"), setOf("b"), setOf("b")))
        assertEquals(SignatureState.UNKNOWN, compareSigners(setOf("a"), emptySet(), emptySet()))
    }

    @Test fun failureMessages() {
        assertEquals("Installation was cancelled.", failureText(3, "INSTALL_FAILED_ABORTED: User rejected"))
        assertEquals("Not enough storage.", failureText(1, "INSTALL_FAILED_INSUFFICIENT_STORAGE"))
        assertEquals("Android could not install this package.", failureText(1, ""))
    }

    @Test fun onlyRunningPhasesAreBusy() {
        assertEquals(listOf(Phase.STAGING, Phase.AWAITING_USER, Phase.INSTALLING), Phase.entries.filter { it.isBusy })
    }
}
