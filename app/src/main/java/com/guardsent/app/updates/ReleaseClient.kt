package com.guardsent.app.updates

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.json.JSONArray

data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val tagName: String,
    val changelog: String,
    val apkFileName: String,
    val apkUrl: String,
    val checksumUrl: String,
    val sha256: String
)

internal class ReleaseClient(
    private val cacheDirectory: File,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val apiUrl: HttpUrl = LATEST_RELEASE_URL,
    private val releaseRoot: HttpUrl = RELEASE_ROOT
) {
    private val safeClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val releasesUrl = apiUrl.newBuilder()
        .removePathSegment(apiUrl.pathSize - 1)
        .addQueryParameter("per_page", "20").build()

    suspend fun checkForUpdate(
        installedVersionCode: Long,
        channel: UpdateChannel = UpdateChannel.STABLE
    ): ReleaseInfo? = withContext(Dispatchers.IO) {
        val stableBytes = requestBytes(apiUrl, MAX_METADATA_BYTES)
        val stable = if (stableBytes.isEmpty()) null else
            JSONObject(stableBytes.toString(Charsets.UTF_8)).let { release ->
                if (matchesChannel(release, UpdateChannel.STABLE)) parseRelease(release, installedVersionCode)
                else null
            }
        if (channel == UpdateChannel.STABLE) return@withContext stable

        val response = JSONArray(requestBytes(releasesUrl, MAX_METADATA_BYTES).toString(Charsets.UTF_8))
        var best = stable
        for (index in 0 until minOf(response.length(), 20)) {
            val release = response.getJSONObject(index)
            if (!matchesChannel(release, UpdateChannel.EXPERIMENTAL) ||
                UpdateChannel.fromTag(release.optString("tag_name")) != UpdateChannel.EXPERIMENTAL) continue
            val candidate = parseRelease(release, maxOf(installedVersionCode, best?.versionCode?.toLong() ?: 0L))
            if (candidate != null) best = candidate
        }
        best
    }

    private fun matchesChannel(release: JSONObject, channel: UpdateChannel): Boolean {
        val tag = release.optString("tag_name")
        val taggedChannel = UpdateChannel.fromTag(tag) ?: return false
        return release.opt("draft") is Boolean && release.opt("prerelease") is Boolean &&
            !release.optBoolean("draft") &&
            release.optBoolean("prerelease") == (taggedChannel == UpdateChannel.EXPERIMENTAL) &&
            channel.accepts(tag)
    }

    private suspend fun parseRelease(release: JSONObject, installedVersionCode: Long): ReleaseInfo? {
        val tag = release.getString("tag_name")
        val assets = release.getJSONArray("assets")
        val assetUrls = buildMap {
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                put(asset.getString("name"), asset.getString("browser_download_url"))
            }
        }
        val metadataUrl = officialAssetUrl(tag, "release-metadata.json")
        require(assetUrls["release-metadata.json"] == metadataUrl.toString()) {
            "Metadados de release ausentes ou com origem inválida"
        }
        val metadata = JSONObject(requestBytes(metadataUrl, MAX_METADATA_BYTES).toString(Charsets.UTF_8))
        require(metadata.getString("packageName") == APP_PACKAGE) { "Package da release não corresponde" }
        val versionCode = metadata.getInt("versionCode")
        val versionName = metadata.getString("versionName")
        val apkName = metadata.getString("apkFile")
        val checksumName = metadata.getString("checksumFile")
        require(versionCode > 0) { "VersionCode inválido" }
        require(UpdateChannel.fromTag(tag) != null && tag == "v$versionName") {
            "Versão e tag da release não correspondem"
        }
        require(apkName == "guardsent-$tag.apk" && checksumName == "$apkName.sha256") {
            "Nomes de assets da release inválidos"
        }
        val apkUrl = officialAssetUrl(tag, apkName)
        val checksumUrl = officialAssetUrl(tag, checksumName)
        require(assetUrls[apkName] == apkUrl.toString() && assetUrls[checksumName] == checksumUrl.toString()) {
            "Assets da release ausentes ou com origem inválida"
        }
        if (versionCode <= installedVersionCode) return null
        val checksumText = requestBytes(checksumUrl, MAX_CHECKSUM_BYTES).toString(Charsets.UTF_8)
        val checksum = CHECKSUM_PATTERN.matchEntire(checksumText.trim())
            ?.groupValues?.get(1)?.lowercase()
            ?: throw IOException("Checksum SHA-256 inválido")
        return ReleaseInfo(
            versionCode = versionCode,
            versionName = versionName,
            tagName = tag,
            changelog = release.optString("body").trim(),
            apkFileName = apkName,
            apkUrl = apkUrl.toString(),
            checksumUrl = checksumUrl.toString(),
            sha256 = checksum
        )
    }

    suspend fun download(
        release: ReleaseInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            require(UpdateChannel.fromTag(release.tagName) != null &&
                release.tagName == "v${release.versionName}" &&
                release.apkFileName == "guardsent-${release.tagName}.apk") { "Identificação do APK inválida" }
            require(release.apkUrl == officialAssetUrl(release.tagName, release.apkFileName).toString()) {
                "Origem do APK não é oficial"
            }
            require(release.sha256.matches(Regex("[0-9a-f]{64}"))) { "Checksum SHA-256 inválido" }

            val updateDirectory = File(cacheDirectory, UPDATE_DIRECTORY)
            if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
                throw IOException("Não foi possível preparar o armazenamento temporário")
            }
            cleanupTemporaryFiles()

            val partialFile = synchronized(partialFilesLock) {
                File.createTempFile("${release.versionName}.", ".part", updateDirectory).also {
                    activePartialFiles.add(it.absolutePath)
                }
            }
            val finalFile = cachedApk(release)
            val request = Request.Builder().url(release.apkUrl).header("User-Agent", USER_AGENT).build()
            try {
                executeTrusted(request) { response ->
                    if (!isTrustedDownloadHost(response.request.url)) throw IOException("Redirecionamento para origem não confiável")
                    if (!response.isSuccessful) throw httpFailure(response, "APK da release", "Download")
                    val body = response.body ?: throw IOException("Resposta sem conteúdo")
                    val total = body.contentLength()
                    if (total == 0L || total > MAX_APK_BYTES) throw IOException("Tamanho do APK inválido")
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(partialFile).use { output ->
                            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                downloaded += count
                                if (downloaded > MAX_APK_BYTES || (total > 0 && downloaded > total)) {
                                    throw IOException("O APK excede o tamanho informado")
                                }
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                                onProgress(downloaded, total)
                            }
                        }
                    }
                    if (downloaded == 0L || (total > 0 && downloaded != total)) {
                        throw IOException("Download interrompido ou incompleto")
                    }
                    if (!digest.digest().toHex().equals(release.sha256, ignoreCase = true)) {
                        throw IOException("SHA-256 do APK não corresponde ao publicado")
                    }
                }
                currentCoroutineContext().ensureActive()
                // Publish atomically. A previous controller may already have opened the same
                // immutable, checksum-addressed file for Android's package installer.
                Files.move(partialFile.toPath(), finalFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                finalFile
            } catch (failure: Throwable) {
                partialFile.delete()
                throw failure
            } finally {
                synchronized(partialFilesLock) { activePartialFiles.remove(partialFile.absolutePath) }
            }
        }
    }

    fun cachedApk(release: ReleaseInfo): File {
        require(UpdateChannel.fromTag(release.tagName) != null &&
            release.tagName == "v${release.versionName}" &&
            release.sha256.matches(Regex("[0-9a-f]{64}")))
        return File(File(cacheDirectory, UPDATE_DIRECTORY), "${release.versionCode}-${release.sha256}.apk")
    }

    // A completed APK may still be consumed by a different Activity or Android's installer.
    // Let the system reclaim completed cache files; only orphaned partials are disposable here.
    fun cleanupTemporaryFiles() {
        synchronized(partialFilesLock) {
            File(cacheDirectory, UPDATE_DIRECTORY).listFiles()
                ?.filter {
                    it.name.endsWith(".part") && it.absolutePath !in activePartialFiles
                }
                ?.forEach(File::delete)
        }
    }

    private suspend fun requestBytes(url: HttpUrl, limit: Int): ByteArray {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return executeTrusted(request) { response ->
                if (response.request.url.host != url.host && !isTrustedDownloadHost(response.request.url)) {
                    throw IOException("Redirecionamento para origem não confiável")
                }
                if (!response.isSuccessful) {
                    if (response.code == 404 && url == apiUrl) return@executeTrusted ByteArray(0)
                    val source = when {
                        url == apiUrl || url == releasesUrl -> "API do GitHub"
                        url.encodedPath.endsWith("release-metadata.json") -> "metadados da release"
                        url.encodedPath.endsWith(".sha256") -> "checksum da release"
                        else -> "arquivo da release"
                    }
                    throw httpFailure(response, source, "Verificação")
                }
                val body = response.body ?: throw IOException("Resposta sem conteúdo")
                if (body.contentLength() > limit) throw IOException("Resposta excede o tamanho permitido")
                val output = ByteArrayOutputStream(minOf(limit, 8 * 1024))
                body.byteStream().use { input ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > limit) {
                            throw IOException("Resposta excede o tamanho permitido")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                output.toByteArray()
            }
    }

    private fun httpFailure(response: Response, source: String, operation: String): IOException {
        if (response.code != 403 && response.code != 429) {
            return IOException("$operation falhou: $source (HTTP ${response.code}).")
        }
        val exhausted = response.header("X-RateLimit-Remaining") == "0"
        val nowSeconds = System.currentTimeMillis() / 1000L
        val retryAfter = response.header("Retry-After")?.let { value ->
            value.toLongOrNull()?.takeIf { it > 0 } ?: runCatching {
                ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond() - nowSeconds
            }.getOrNull()
        }
        val resetAfter = if (exhausted) response.header("X-RateLimit-Reset")
            ?.toLongOrNull()?.takeIf { it > nowSeconds }?.minus(nowSeconds) else null
        // Treat server headers as advisory, never log redirect URLs or credentials.
        val wait = listOfNotNull(retryAfter, resetAfter).filter { it in 1..86400 }.maxOrNull()
        val limited = exhausted || response.code == 429 || wait != null
        val detail = if (limited) "limite de consultas atingido" else "acesso temporariamente recusado"
        val guidance = if (wait != null) "Tente novamente em cerca de ${(wait + 59) / 60} min."
            else "Tente novamente mais tarde."
        return IOException("$source: $detail (HTTP ${response.code}). $guidance")
    }

    /** Never follow an intermediate redirect before validating its destination. */
    private suspend fun <T> executeTrusted(request: Request, consume: suspend (Response) -> T): T = coroutineScope {
        var url = request.url
        repeat(MAX_REDIRECTS + 1) { hop ->
            if (!isTrustedDownloadHost(url)) throw IOException("Origem HTTP não autorizada")
            currentCoroutineContext().ensureActive()
            val call = safeClient.newCall(request.newBuilder().url(url).build())
            val cancellation = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { call.cancel() }
            }
            try {
                val response = call.execute()
                if (response.code in REDIRECT_STATUS_CODES) {
                    val location = response.header("Location")
                    response.close()
                    if (hop == MAX_REDIRECTS || location.isNullOrBlank()) {
                        throw IOException("Excesso de redirecionamentos ou Location ausente")
                    }
                    val next = url.resolve(location) ?: throw IOException("Location inválido")
                    if (!isTrustedDownloadHost(next)) throw IOException("Redirecionamento não confiável")
                    url = next
                } else {
                    if (response.code in 300..399) {
                        response.close()
                        throw IOException("Redirecionamento não suportado")
                    }
                    return@coroutineScope response.use { consume(it) }
                }
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                throw failure
            } finally {
                cancellation.cancel()
            }
        }
        throw IOException("Redirecionamentos excessivos")
    }

    private fun officialAssetUrl(tag: String, fileName: String): HttpUrl =
        releaseRoot.newBuilder().addPathSegment(tag).addPathSegment(fileName).build()

    private fun isTrustedDownloadHost(url: HttpUrl): Boolean =
        (url.isHttps && url.port == 443 ||
            releaseRoot.scheme == "http" && url.host == releaseRoot.host && url.host == apiUrl.host) &&
            url.username.isEmpty() && url.password.isEmpty() && (
                url.host == apiUrl.host ||
                url.host == releaseRoot.host ||
                url.host == "release-assets.githubusercontent.com" ||
                url.host == "objects.githubusercontent.com"
            )

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    companion object {
        private val downloadMutex = Mutex()
        private val partialFilesLock = Any()
        private val activePartialFiles = mutableSetOf<String>()
        const val APP_PACKAGE = "com.guardsent.app"
        const val UPDATE_DIRECTORY = "updates"
        private const val USER_AGENT = "Guardsent-Android-Updater"
        private const val MAX_METADATA_BYTES = 1024 * 1024
        private const val MAX_CHECKSUM_BYTES = 1024
        private const val MAX_APK_BYTES = 200L * 1024 * 1024
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
        private val CHECKSUM_PATTERN = Regex("^([a-fA-F0-9]{64})(?:\\s+\\*?.+)?$")
        private val LATEST_RELEASE_URL =
            "https://api.github.com/repos/pethersonzada/guardsent-mobile/releases/latest".toHttpUrl()
        private val RELEASE_ROOT =
            "https://github.com/pethersonzada/guardsent-mobile/releases/download".toHttpUrl()
    }
}
