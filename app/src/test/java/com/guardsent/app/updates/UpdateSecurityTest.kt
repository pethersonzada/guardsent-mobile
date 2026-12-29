package com.guardsent.app.updates

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSecurityTest {
    @Test
    fun onlyHigherVersionCodesAreAccepted() {
        assertTrue(UpdateSecurity.isNewer(3, 2))
        assertFalse(UpdateSecurity.isNewer(2, 2))
        assertFalse(UpdateSecurity.isNewer(1, 2))
    }

    @Test
    fun checksumMustMatchTheWholeFile() {
        val apk = File.createTempFile("guardsent", ".apk")
        try {
            apk.writeBytes("valid apk bytes".toByteArray())
            val validHash = apk.readBytes().sha256()
            assertTrue(UpdateSecurity.checksumMatches(apk, validHash))
            assertFalse(UpdateSecurity.checksumMatches(apk, "0".repeat(64)))
            assertFalse(UpdateSecurity.checksumMatches(apk, "not-a-hash"))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun packageAndVersionMustMatchAndNotDowngrade() {
        val release = releaseInfo(versionCode = 4)
        assertTrue(UpdateSecurity.packageAndVersionMatch("com.guardsent.app", 4, release, 3))
        assertFalse(UpdateSecurity.packageAndVersionMatch("com.other.app", 4, release, 3))
        assertFalse(UpdateSecurity.packageAndVersionMatch("com.guardsent.app", 3, release, 3))
        assertFalse(UpdateSecurity.packageAndVersionMatch("com.guardsent.app", 3, release, 4))
    }

    @Test
    fun onlyExactInstalledSigningCertificatesAreAccepted() {
        assertTrue(UpdateSecurity.signaturesCompatible(setOf("cert-a"), setOf("cert-a")))
        assertFalse(UpdateSecurity.signaturesCompatible(setOf("cert-a"), setOf("cert-b")))
        assertFalse(UpdateSecurity.signaturesCompatible(emptySet(), emptySet()))
        assertFalse(UpdateSecurity.signaturesCompatible(setOf("cert-a", "cert-b"), setOf("cert-a")))
    }

    @Test
    fun releaseAssetsMustUseTheExactOfficialRepositoryPath() {
        assertTrue(UpdateSecurity.isOfficialAsset(releaseInfo()))
        assertFalse(UpdateSecurity.isOfficialAsset(releaseInfo(apkUrl = "https://example.com/app.apk")))
        assertFalse(UpdateSecurity.isOfficialAsset(releaseInfo(tagName = "v0.2.1")))
        assertFalse(UpdateSecurity.isOfficialAsset(releaseInfo().copy(sha256 = "invalid")))
    }

    private fun releaseInfo(
        versionCode: Int = 3,
        tagName: String = "v0.2.0",
        apkUrl: String = "https://github.com/pethersonzada/guardsent-mobile/releases/download/v0.2.0/guardsent-v0.2.0.apk"
    ) = ReleaseInfo(
        versionCode = versionCode,
        versionName = "0.2.0",
        tagName = tagName,
        changelog = "Test",
        apkFileName = "guardsent-v0.2.0.apk",
        apkUrl = apkUrl,
        checksumUrl = "https://github.com/pethersonzada/guardsent-mobile/releases/download/v0.2.0/guardsent-v0.2.0.apk.sha256",
        sha256 = "a".repeat(64)
    )

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }
}
