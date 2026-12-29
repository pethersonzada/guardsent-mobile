package com.guardsent.app.updates

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

    @Test fun cancellationInterruptsWaitingForHeaders(): Unit = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val job = launch(Dispatchers.IO) { client().download(candidate("apk".toByteArray())) { _, _ -> } }
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        withTimeout(2_000) { job.cancelAndJoin() }
        assertNoPartialFiles()
    }

    @Test fun cancellationInterruptsSlowBodyAndDeletesPartialFile(): Unit = runBlocking {
        val body = "a".repeat(32_768)
        server.enqueue(MockResponse().setBody(body).throttleBody(1, 1, TimeUnit.SECONDS))
        val received = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) {
            client().download(candidate(body.toByteArray())) { _, _ -> received.complete(Unit) }
        }
        withTimeout(5_000) { received.await() }
        withTimeout(2_000) { job.cancelAndJoin() }
        assertNoPartialFiles()
    }

    @Test fun cleanupFromAnotherControllerPreservesAnActivePartialFile(): Unit = runBlocking {
        val body = "a".repeat(32_768)
        server.enqueue(MockResponse().setBody(body).throttleBody(1, 1, TimeUnit.SECONDS))
        val received = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) {
            client().download(candidate(body.toByteArray())) { _, _ -> received.complete(Unit) }
        }
        withTimeout(5_000) { received.await() }
        val directory = File(cache, ReleaseClient.UPDATE_DIRECTORY)
        val partial = directory.listFiles().orEmpty().single { it.name.endsWith(".part") }
        client().cleanupTemporaryFiles()
        assertTrue(partial.exists())
        withTimeout(2_000) { job.cancelAndJoin() }
        assertNoPartialFiles()
    }

    @Test fun anotherControllerWaitsForCancelledDownloadToFinish(): Unit = runBlocking {
        val bytes = "complete apk".toByteArray()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setBody(bytes.toString(Charsets.UTF_8)))
        val first = launch(Dispatchers.IO) { client().download(candidate(bytes)) { _, _ -> } }
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        val second = async(Dispatchers.IO) { client().download(candidate(bytes)) { _, _ -> } }
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        withTimeout(2_000) { first.cancelAndJoin() }
        val result = withTimeout(5_000) { second.await() }
        assertEquals(bytes.toList(), result.readBytes().toList())
        assertNoPartialFiles()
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
        assertNoPartialFiles()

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
        assertNoPartialFiles()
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

    @Test fun rateLimitReportsSourceAndRetryWindowWithoutLeakingHeaders(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403)
            .setHeader("Retry-After", "120").setHeader("X-RateLimit-Remaining", "0"))
        val apiFailure = assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
        assertTrue(apiFailure.message.orEmpty().contains("API do GitHub"))
        assertTrue(apiFailure.message.orEmpty().contains("2 min"))

        server.enqueue(MockResponse().setBody(releaseJson().toString()))
        server.enqueue(MockResponse().setResponseCode(403).setHeader("Retry-After", "60"))
        val metadataFailure = assertThrows(java.io.IOException::class.java) {
            runBlocking { client().checkForUpdate(1) }
        }
        assertTrue(metadataFailure.message.orEmpty().contains("metadados da release"))

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "180"))
        val apkFailure = assertThrows(java.io.IOException::class.java) {
            runBlocking { client().download(candidate("apk".toByteArray())) { _, _ -> } }
        }
        assertTrue(apkFailure.message.orEmpty().contains("APK da release"))
        assertTrue(apkFailure.message.orEmpty().contains("3 min"))
        assertNoPartialFiles()
    }

    @Test
    fun startupCleanupPreservesCompleteApkAndRemovesPartialDownload() {
        val directory = File(cache, ReleaseClient.UPDATE_DIRECTORY).apply { mkdirs() }
        val complete = File(directory, "0.2.0.apk").apply { writeText("complete") }
        val partial = File(directory, "0.3.0.apk.part").apply { writeText("partial") }
        client().cleanupTemporaryFiles()
        assertTrue(complete.isFile)
        assertFalse(partial.exists())
        client().cleanupTemporaryFiles()
        assertTrue(complete.isFile)
    }

    @Test fun changedChecksumDoesNotReplaceApkHeldByAnotherController(): Unit = runBlocking {
        val oldBytes = "old apk".toByteArray()
        val newBytes = "new apk".toByteArray()
        server.enqueue(MockResponse().setBody(oldBytes.toString(Charsets.UTF_8)))
        val first = client().download(candidate(oldBytes)) { _, _ -> }
        server.enqueue(MockResponse().setBody(newBytes.toString(Charsets.UTF_8)))
        val second = client().download(candidate(newBytes)) { _, _ -> }
        client().cleanupTemporaryFiles()
        assertTrue(first != second)
        assertEquals(oldBytes.toList(), first.readBytes().toList())
        assertEquals(newBytes.toList(), second.readBytes().toList())
        assertNoPartialFiles()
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

    @Test
    fun stableChannelRejectsPrereleaseAndDraftWithoutFetchingAssets(): Unit = runBlocking {
        server.enqueue(MockResponse().setBody(releaseJson("v0.3.0-beta.1", true).toString()))
        assertNull(client().checkForUpdate(1))
        server.enqueue(MockResponse().setBody(releaseJson().put("draft", true).toString()))
        assertNull(client().checkForUpdate(1))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun experimentalChoosesHighestVersionCodeAndIgnoresDrafts(): Unit = runBlocking {
        enqueueValidRelease("stable".toByteArray())
        val tags = listOf("v0.4.0-beta.2", "v0.4.0-beta.1", "v0.4.0-beta.3")
        server.enqueue(MockResponse().setBody(org.json.JSONArray().apply {
            put(releaseJson(tags[0], true))
            put(releaseJson(tags[1], true))
            put(releaseJson(tags[2], true).put("draft", true))
            put(releaseJson("v0.9.0-beta.1", false))
        }.toString()))
        server.enqueue(MockResponse().setBody(metadataFor(tags[0], 7)))
        server.enqueue(MockResponse().setBody("a".repeat(64)))
        server.enqueue(MockResponse().setBody(metadataFor(tags[1], 5)))
        val result = client().checkForUpdate(1, UpdateChannel.EXPERIMENTAL)
        assertEquals(7, result?.versionCode)
        assertEquals(tags[0], result?.tagName)
        assertEquals(7, server.requestCount)
    }

    @Test
    fun experimentalReturnsStableWhenBetaIsOlderAndNeverDowngrades(): Unit = runBlocking {
        enqueueValidRelease("stable".toByteArray())
        val tag = "v0.4.0-beta.1"
        server.enqueue(MockResponse().setBody(org.json.JSONArray().put(releaseJson(tag, true)).toString()))
        server.enqueue(MockResponse().setBody(metadataFor(tag, 1)))
        assertEquals("v0.2.0", client().checkForUpdate(1, UpdateChannel.EXPERIMENTAL)?.tagName)

        server.enqueue(MockResponse().setBody(releaseJson().toString()))
        server.enqueue(MockResponse().setBody(metadataFor("v0.2.0", 2)))
        server.enqueue(MockResponse().setBody(org.json.JSONArray().put(releaseJson(tag, true)).toString()))
        server.enqueue(MockResponse().setBody(metadataFor(tag, 3)))
        assertNull(client().checkForUpdate(3, UpdateChannel.EXPERIMENTAL))
    }

    @Test
    fun strictTagsPreventPathTraversalAndUnknownChannels() {
        assertEquals(UpdateChannel.EXPERIMENTAL, UpdateChannel.fromTag("v0.4.0-beta.1"))
        assertTrue(UpdateChannel.EXPERIMENTAL.accepts("v0.4.0"))
        assertFalse(UpdateChannel.STABLE.accepts("v0.4.0-beta.1"))
        assertNull(UpdateChannel.fromTag("v0.4.0-beta.0"))
        assertNull(UpdateChannel.fromTag("v0.4.0/../beta.1"))
    }

    private fun metadataFor(tag: String, code: Int): String = JSONObject()
        .put("packageName", ReleaseClient.APP_PACKAGE)
        .put("versionCode", code)
        .put("versionName", tag.removePrefix("v"))
        .put("apkFile", "guardsent-$tag.apk")
        .put("checksumFile", "guardsent-$tag.apk.sha256")
        .toString()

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

    private fun releaseJson(tag: String = "v0.2.0", prerelease: Boolean = false): JSONObject {
        val apkName = "guardsent-$tag.apk"
        val metadataUrl = assetUrl("release-metadata.json", tag)
        val apkUrl = assetUrl(apkName, tag)
        val checksumUrl = assetUrl("$apkName.sha256", tag)
        return JSONObject()
            .put("tag_name", tag)
            .put("prerelease", prerelease)
            .put("draft", false)
            .put("body", "Fixes and improvements")
            .put("assets", org.json.JSONArray().apply {
                put(asset("release-metadata.json", metadataUrl))
                put(asset(apkName, apkUrl))
                put(asset("$apkName.sha256", checksumUrl))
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

    private fun assertNoPartialFiles() {
        val files = File(cache, ReleaseClient.UPDATE_DIRECTORY).listFiles().orEmpty()
        assertTrue(files.none { it.name.endsWith(".part") })
    }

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

    private fun assetUrl(name: String, tag: String = "v0.2.0"): HttpUrl =
        releaseRoot.newBuilder().addPathSegment(tag).addPathSegment(name).build()

    private fun client() = ReleaseClient(
        cacheDirectory = cache,
        apiUrl = server.url("/api/latest"),
        releaseRoot = releaseRoot
    )

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
