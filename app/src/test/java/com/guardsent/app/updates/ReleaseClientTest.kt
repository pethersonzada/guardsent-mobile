package com.guardsent.app.updates

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReleaseClientTest {
    private lateinit var server: MockWebServer
    private lateinit var cache: File
    private lateinit var releaseRoot: HttpUrl

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        cache = Files.createTempDirectory("guardsent-update-test").toFile()
        releaseRoot = server.url("/download")
    }

    @After
    fun tearDown() {
        server.shutdown()
        cache.deleteRecursively()
    }

    @Test
    fun parsesOfficialReleaseAndRejectsSameOrOlderVersions(): Unit = runBlocking {
        enqueueValidRelease("release apk".toByteArray())
        val candidate = client().checkForUpdate(1)
        assertNotNull(candidate)
        assertEquals(2, candidate?.versionCode)
        assertEquals("0.2.0", candidate?.versionName)
        assertEquals("Fixes and improvements", candidate?.changelog)

        enqueueValidRelease("release apk".toByteArray())
        assertNull(client().checkForUpdate(2))
    }

    @Test
    fun rejectsInvalidPackageMetadataAndChecksumResponses(): Unit = runBlocking {
        val invalidMetadata = JSONObject(metadata("release apk".toByteArray())).put("packageName", "other.package")
        enqueueApiAndMetadata(invalidMetadata.toString())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }

        enqueueRelease("release apk".toByteArray(), metadata("release apk".toByteArray()), "not a checksum")
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
    }

    @Test
    fun reportsHttpAndConnectionFailures(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }

        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
    }

    @Test
    fun verifiesDownloadAndRemovesTruncatedPartialFiles(): Unit = runBlocking {
        val bytes = "complete apk".toByteArray()
        val release = candidate(bytes)
        server.enqueue(
            MockResponse()
                .setBody("truncated")
                .setHeader("Content-Length", "100")
        )
        assertThrows(Exception::class.java) {
            runBlocking { client().download(release) { _, _ -> } }
        }
        assertFalse(File(cache, "${ReleaseClient.UPDATE_DIRECTORY}/0.2.0.apk.part").exists())

        server.enqueue(MockResponse().setBody(bytes.toString(Charsets.UTF_8)))
        val file = client().download(release) { _, _ -> }
        assertTrue(UpdateSecurity.checksumMatches(file, release.sha256))
        assertEquals(bytes.toList(), file.readBytes().toList())
    }

    @Test
    fun refusesChecksumMismatchAndUntrustedDownloadUrls(): Unit = runBlocking {
        val bytes = "different apk".toByteArray()
        val wrongChecksum = candidate("expected apk".toByteArray())
        server.enqueue(MockResponse().setBody(bytes.toString(Charsets.UTF_8)))
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().download(wrongChecksum) { _, _ -> } }
        }

        val untrusted = candidate(bytes).copy(apkUrl = "https://attacker.invalid/guardsent.apk")
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { client().download(untrusted) { _, _ -> } }
        }
    }


    @Test
    fun refusesUntrustedIntermediateRedirectBeforeSendingRequest(): Unit = runBlocking {
        val release = candidate("apk".toByteArray())
        server.enqueue(
            MockResponse().setResponseCode(302)
                .setHeader("Location", "https://attacker.invalid/steal")
        )
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().download(release) { _, _ -> } }
        }
        assertFalse(File(cache, "${ReleaseClient.UPDATE_DIRECTORY}/0.2.0.apk.part").exists())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun followsValidatedRelativeRedirectsAndRejectsLoops(): Unit = runBlocking {
        val bytes = "apk bytes".toByteArray()
        val release = candidate(bytes)
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/download/redirected"))
        server.enqueue(MockResponse().setBody(bytes.toString(Charsets.UTF_8)))
        val file = client().download(release) { _, _ -> }
        assertTrue(UpdateSecurity.checksumMatches(file, release.sha256))

        repeat(6) {
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/download/redirected"))
        }
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().download(release) { _, _ -> } }
        }
    }

    @Test
    fun distinguishesMissingReleaseFromRateLimit(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(client().checkForUpdate(1))
        server.enqueue(MockResponse().setResponseCode(403).setHeader("X-RateLimit-Remaining", "0"))
        val failure = assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
        assertTrue(failure.message.orEmpty().contains("limite de consultas"))
        server.enqueue(MockResponse().setResponseCode(429))
        assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
    }

    @Test
    fun startupCleanupPreservesCompleteApkAndRemovesPartialDownload() {
        val directory = File(cache, ReleaseClient.UPDATE_DIRECTORY).apply { mkdirs() }
        val complete = File(directory, "0.2.0.apk").apply { writeText("complete") }
        val partial = File(directory, "0.3.0.apk.part").apply { writeText("partial") }
        client().cleanupTemporaryFiles()
        assertTrue(complete.isFile)
        assertFalse(partial.exists())
        client().cleanupTemporaryFiles(removeDownloadedApks = true)
        assertFalse(complete.exists())
    }

    @Test
    fun corruptedCachedApkFailsChecksum(): Unit = runBlocking {
        val bytes = "complete apk".toByteArray()
        val release = candidate(bytes)
        server.enqueue(MockResponse().setBody(bytes.toString(Charsets.UTF_8)))
        val file = client().download(release) { _, _ -> }
        assertTrue(UpdateSecurity.checksumMatches(file, release.sha256))
        file.appendText("corrupted")
        assertFalse(UpdateSecurity.checksumMatches(file, release.sha256))
        file.delete()
        assertFalse(UpdateSecurity.checksumMatches(file, release.sha256))
    }

    private fun enqueueValidRelease(apk: ByteArray) {
        enqueueRelease(apk, metadata(apk), sha256(apk))
    }

    private fun enqueueRelease(apk: ByteArray, metadata: String, checksum: String) {
        enqueueApiAndMetadata(metadata)
        server.enqueue(MockResponse().setBody("$checksum  guardsent-v0.2.0.apk\n"))
    }

    private fun enqueueApiAndMetadata(metadata: String) {
        server.enqueue(MockResponse().setBody(releaseJson().toString()))
        server.enqueue(MockResponse().setBody(metadata))
    }

    private fun releaseJson(): JSONObject {
        val metadataUrl = assetUrl("release-metadata.json")
        val apkUrl = assetUrl("guardsent-v0.2.0.apk")
        val checksumUrl = assetUrl("guardsent-v0.2.0.apk.sha256")
        return JSONObject()
            .put("tag_name", "v0.2.0")
            .put("body", "Fixes and improvements")
            .put("assets", org.json.JSONArray().apply {
                put(asset("release-metadata.json", metadataUrl))
                put(asset("guardsent-v0.2.0.apk", apkUrl))
                put(asset("guardsent-v0.2.0.apk.sha256", checksumUrl))
            })
    }

    private fun asset(name: String, url: HttpUrl) =
        JSONObject().put("name", name).put("browser_download_url", url.toString())

    private fun metadata(@Suppress("UNUSED_PARAMETER") apk: ByteArray) = JSONObject()
        .put("packageName", "com.guardsent.app")
        .put("versionCode", 2)
        .put("versionName", "0.2.0")
        .put("apkFile", "guardsent-v0.2.0.apk")
        .put("checksumFile", "guardsent-v0.2.0.apk.sha256")
        .toString()

    private fun candidate(apk: ByteArray) = ReleaseInfo(
        versionCode = 2,
        versionName = "0.2.0",
        tagName = "v0.2.0",
        changelog = "Test",
        apkFileName = "guardsent-v0.2.0.apk",
        apkUrl = assetUrl("guardsent-v0.2.0.apk").toString(),
        checksumUrl = assetUrl("guardsent-v0.2.0.apk.sha256").toString(),
        sha256 = sha256(apk)
    )

    private fun assetUrl(name: String): HttpUrl =
        releaseRoot.newBuilder().addPathSegment("v0.2.0").addPathSegment(name).build()

    private fun client() = ReleaseClient(
        cacheDirectory = cache,
        apiUrl = server.url("/api/latest"),
        releaseRoot = releaseRoot
    )

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
