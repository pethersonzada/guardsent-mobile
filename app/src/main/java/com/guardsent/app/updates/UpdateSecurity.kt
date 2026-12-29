package com.guardsent.app.updates

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object UpdateSecurity {
    fun isNewer(candidateVersionCode: Long, installedVersionCode: Long): Boolean =
        candidateVersionCode > installedVersionCode

    fun checksumMatches(file: File, expectedSha256: String): Boolean {
        if (!expectedSha256.matches(Regex("[a-fA-F0-9]{64}")) || !file.isFile) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHex().equals(expectedSha256, ignoreCase = true)
    }

    fun isOfficialAsset(release: ReleaseInfo): Boolean {
        if (UpdateChannel.fromTag(release.tagName) == null ||
            !release.sha256.matches(Regex("[0-9a-f]{64}"))) return false
        val root = "https://github.com/pethersonzada/guardsent-mobile/releases/download"
        val expectedApk = "$root/${release.tagName}/${release.apkFileName}"
        val expectedChecksum = "$expectedApk.sha256"
        return release.apkFileName == "guardsent-${release.tagName}.apk" &&
            release.tagName == "v${release.versionName}" &&
            release.apkUrl == expectedApk &&
            release.checksumUrl == expectedChecksum &&
            release.apkUrl.toHttpUrlOrNull()?.isHttps == true
    }

    fun signaturesCompatible(installed: Set<String>, candidate: Set<String>): Boolean =
        installed.isNotEmpty() && installed == candidate

    fun packageAndVersionMatch(
        actualPackage: String?,
        actualVersionCode: Long,
        release: ReleaseInfo,
        installedVersionCode: Long
    ): Boolean = actualPackage == ReleaseClient.APP_PACKAGE &&
        actualVersionCode == release.versionCode.toLong() &&
        isNewer(actualVersionCode, installedVersionCode)

    fun validateApk(context: Context, file: File, release: ReleaseInfo): Boolean {
        if (!isOfficialAsset(release) || !checksumMatches(file, release.sha256)) return false
        val packageManager = context.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val current = packageManager.getPackageInfo(context.packageName, flags)
        val archive = packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("O arquivo não é um APK válido")
        val currentSigning = current.signingInfo ?: throw IOException("Não foi possível ler o certificado instalado")
        val archiveSigning = archive.signingInfo ?: throw IOException("O APK não possui assinatura válida")
        val installedDigests = currentSigning.apkContentsSigners.map { it.toByteArray().sha256() }.toSet()
        val candidateDigests = archiveSigning.apkContentsSigners.map { it.toByteArray().sha256() }.toSet()
        if (archive.versionName != release.versionName || !packageAndVersionMatch(
                archive.packageName,
                archive.longVersionCode,
                release,
                current.longVersionCode
            )
        ) {
            throw IOException("Package ou VersionCode do APK não é válido")
        }
        if (!signaturesCompatible(installedDigests, candidateDigests)) {
            throw IOException("O certificado do APK diverge do aplicativo instalado")
        }
        return true
    }

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(this).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
