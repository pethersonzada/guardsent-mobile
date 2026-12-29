package com.guardsent.app.updates

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UpdateScreenState(
    val installedVersionName: String,
    val installedVersionCode: Long,
    val available: ReleaseInfo?,
    val checking: Boolean,
    val downloading: Boolean,
    val downloadedFile: File?,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val automaticChecks: Boolean,
    val intervalDays: Int,
    val lastCheckedAt: Long,
    val canInstallUnknownApps: Boolean,
    val error: String?,
    val errorStage: String? = null,
    val preparingInstall: Boolean = false,
    val channel: UpdateChannel = UpdateChannel.STABLE
)

internal class UpdateController(context: Context) {
    private val appContext = context.applicationContext
    private val store = UpdateStore(appContext)
    private val client = ReleaseClient(appContext.cacheDir)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(createInitialState())
    val state: StateFlow<UpdateScreenState> = _state.asStateFlow()
    private val storeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val current = _state.value
        val release = store.readRelease(current.installedVersionCode)
        _state.value = current.copy(
            available = release,
            channel = store.selection().channel,
            downloadedFile = current.downloadedFile.takeIf { current.available == release },
            lastCheckedAt = store.lastCheckedAt()
        )
    }
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var installJob: Job? = null
    private var initialized = false

    init {
        store.observe(storeListener)
    }

    fun onAppOpened() {
        if (initialized) return
        initialized = true
        client.cleanupTemporaryFiles()
        UpdateWork.configure(
            appContext,
            _state.value.automaticChecks,
            _state.value.intervalDays
        )
        checkJob = scope.launch {
            _state.value = _state.value.copy(checking = true)
            try {
                val release = _state.value.available
                val file = recoverDownloadedApk(release)
                if (_state.value.available == release) {
                    _state.value = _state.value.copy(downloadedFile = file)
                }
            } finally {
                _state.value = _state.value.copy(checking = false)
            }
        }
        val recovery = checkJob
        scope.launch {
            recovery?.join()
            if (_state.value.automaticChecks) checkForUpdates()
        }
    }

    private suspend fun recoverDownloadedApk(release: ReleaseInfo?): File? = withContext(Dispatchers.IO) {
        if (release == null || !UpdateSecurity.isOfficialAsset(release)) return@withContext null
        // Retain compatibility with APKs downloaded before checksum-addressed caching.
        val candidates = listOf(client.cachedApk(release),
            File(File(appContext.cacheDir, ReleaseClient.UPDATE_DIRECTORY), "${release.versionName}.apk"))
        for (file in candidates) {
            if (!file.isFile) continue
            try {
                if (UpdateSecurity.validateApk(appContext, file, release)) return@withContext file
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w(TAG, "Cached APK validation failed", failure)
            }
        }
        null
    }

    fun onResume() {
        val installed = installedVersion()
        val old = _state.value
        val completedInstall = installed.second > old.installedVersionCode
        _state.value = old.copy(
            installedVersionName = installed.first,
            installedVersionCode = installed.second,
            available = old.available?.takeIf { it.versionCode > installed.second },
            downloadedFile = old.downloadedFile.takeIf { !completedInstall && old.available?.versionCode?.toLong()?.let { it > installed.second } == true },
            error = if (completedInstall) null else old.error,
            errorStage = if (completedInstall) null else old.errorStage,
            canInstallUnknownApps = appContext.packageManager.canRequestPackageInstalls()
        )
    }

    fun checkForUpdates() {
        if (checkJob?.isActive == true || downloadJob?.isActive == true || installJob?.isActive == true) return
        checkJob = scope.launch {
            _state.value = _state.value.copy(checking = true, error = null, errorStage = null)
            try {
                val previous = _state.value
                val selection = store.selection()
                val release = client.checkForUpdate(previous.installedVersionCode, selection.channel)
                if (!store.save(release, selection)) {
                    _state.value = _state.value.copy(checking = false)
                    return@launch
                }
                val oldFile = previous.downloadedFile
                val downloadedFile = if (previous.available == release) {
                    oldFile
                } else {
                    recoverDownloadedApk(release)
                }
                if (store.selection() != selection || store.readRelease(_state.value.installedVersionCode) != release) {
                    _state.value = _state.value.copy(checking = false)
                    return@launch
                }
                _state.value = _state.value.copy(
                    available = release,
                    checking = false,
                    downloadedFile = downloadedFile,
                    lastCheckedAt = store.lastCheckedAt(),
                    error = null
                )
            } catch (cancelled: CancellationException) {
                _state.value = _state.value.copy(checking = false)
                throw cancelled
            } catch (failure: Exception) {
                Log.w(TAG, "Update check failed", failure)
                _state.value = _state.value.copy(
                    checking = false,
                    error = failure.message ?: "Falha de conexão",
                    errorStage = "check"
                )
            }
        }
    }

    fun setChannel(channel: UpdateChannel) {
        if (checkJob?.isActive == true || downloadJob?.isActive == true || installJob?.isActive == true) return
        if (store.selection().channel == channel) return
        store.setChannel(channel)
        client.cleanupTemporaryFiles()
        _state.value = _state.value.copy(
            channel = channel, available = null, downloadedFile = null,
            downloadedBytes = 0L, totalBytes = 0L, lastCheckedAt = 0L,
            error = null, errorStage = null
        )
        checkForUpdates()
    }

    fun startDownload() {
        val release = _state.value.available ?: return
        if (release.versionCode <= _state.value.installedVersionCode ||
            !store.selection().channel.accepts(release.tagName)) return
        if (downloadJob?.isActive == true || checkJob?.isActive == true || installJob?.isActive == true) return
        downloadJob = scope.launch {
            _state.value = _state.value.copy(
                downloading = true,
                downloadedBytes = 0L,
                totalBytes = 0L,
                downloadedFile = null,
                error = null,
                errorStage = null
            )
            try {
                val apk = client.download(release) { downloaded, total ->
                    _state.update { current ->
                        if (current.downloading) current.copy(downloadedBytes = downloaded, totalBytes = total)
                        else current
                    }
                }
                if (_state.value.available != release) {
                    throw IOException("A versão disponível mudou durante o download")
                }
                withContext(Dispatchers.IO) {
                    if (!UpdateSecurity.validateApk(appContext, apk, release)) {
                        throw IOException("O APK não passou na validação de segurança")
                    }
                }
                if (_state.value.available != release) {
                    throw IOException("A versão disponível mudou durante a validação")
                }
                _state.value = _state.value.copy(
                    downloading = false,
                    downloadedFile = apk,
                    error = null,
                    errorStage = null
                )
            } catch (cancelled: CancellationException) {
                _state.value = _state.value.copy(
                    downloading = false,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    error = null,
                    errorStage = null
                )
                throw cancelled
            } catch (failure: Exception) {
                Log.w(TAG, "Update download failed", failure)
                _state.value = _state.value.copy(
                    downloading = false,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    downloadedFile = null,
                    error = failure.message ?: "Falha no download",
                    errorStage = "download"
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun setAutomaticChecks(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTOMATIC_CHECKS, enabled).apply()
        _state.value = _state.value.copy(automaticChecks = enabled)
        UpdateWork.configure(appContext, enabled, _state.value.intervalDays)
    }

    fun setIntervalDays(days: Int) {
        val interval = if (days == 7) 7 else 1
        preferences.edit().putInt(KEY_INTERVAL_DAYS, interval).apply()
        _state.value = _state.value.copy(intervalDays = interval)
        UpdateWork.configure(appContext, _state.value.automaticChecks, interval)
    }

    fun install(activity: Activity) {
        if (checkJob?.isActive == true || downloadJob?.isActive == true || installJob?.isActive == true) return
        val file = _state.value.downloadedFile ?: return
        val release = _state.value.available ?: return
        if (release.versionCode <= _state.value.installedVersionCode ||
            !store.selection().channel.accepts(release.tagName)) return
        if (!activity.packageManager.canRequestPackageInstalls()) {
            try {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
                _state.value = _state.value.copy(error = null, errorStage = null)
            } catch (_: ActivityNotFoundException) {
                _state.value = _state.value.copy(error = "A configuração de instalação não está disponível neste aparelho.", errorStage = "install")
            } catch (_: SecurityException) {
                _state.value = _state.value.copy(error = "Não foi possível abrir a permissão de instalação.", errorStage = "install")
            } catch (_: IllegalStateException) {
                _state.value = _state.value.copy(error = "Não foi possível abrir a permissão de instalação.", errorStage = "install")
            }
            return
        }
        installJob = scope.launch {
            _state.value = _state.value.copy(preparingInstall = true, error = null, errorStage = null)
            var validated = false
            try {
                withContext(Dispatchers.IO) {
                    if (!UpdateSecurity.validateApk(appContext, file, release)) {
                        throw IOException("O APK não passou na validação de segurança")
                    }
                }
                validated = true
                if (_state.value.available != release || _state.value.downloadedFile != file) {
                    throw IOException("A versão disponível mudou durante a validação")
                }
                val contentUri = FileProvider.getUriForFile(
                    activity,
                    "${activity.packageName}.updates",
                    file
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, APK_MIME_TYPE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(intent)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ActivityNotFoundException) {
                _state.value = _state.value.copy(error = "Instalador do Android indisponível", errorStage = "install")
            } catch (failure: Exception) {
                Log.w(TAG, "Could not start Android package installer", failure)
                _state.value = _state.value.copy(downloadedFile = file.takeIf { validated && it.isFile && _state.value.available == release }, error = failure.message ?: "Não foi possível instalar", errorStage = "install")
            } finally {
                _state.value = _state.value.copy(preparingInstall = false)
            }
        }
    }

    fun close() {
        store.stopObserving(storeListener)
        scope.cancel()
    }

    private fun createInitialState(): UpdateScreenState {
        val installed = installedVersion()
        val automatic = preferences.getBoolean(KEY_AUTOMATIC_CHECKS, true)
        val interval = preferences.getInt(KEY_INTERVAL_DAYS, 1).let { if (it == 7) 7 else 1 }
        return UpdateScreenState(
            installedVersionName = installed.first,
            installedVersionCode = installed.second,
            available = store.readRelease(installed.second),
            channel = store.selection().channel,
            checking = false,
            downloading = false,
            downloadedFile = null,
            downloadedBytes = 0L,
            totalBytes = 0L,
            automaticChecks = automatic,
            intervalDays = interval,
            lastCheckedAt = store.lastCheckedAt(),
            canInstallUnknownApps = appContext.packageManager.canRequestPackageInstalls(),
            error = null
        )
    }

    private fun installedVersion(): Pair<String, Long> {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        return (info.versionName ?: "desconhecida") to info.longVersionCode
    }

    companion object {
        private const val PREFERENCES = "guardsent_update_preferences"
        private const val KEY_AUTOMATIC_CHECKS = "automatic_checks"
        private const val KEY_INTERVAL_DAYS = "interval_days"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val TAG = "GuardsentUpdates"
    }
}

/** Retains update jobs across Activity recreation without retaining an Activity. */
internal class UpdateControllerHolder : ViewModel() {
    private var instance: UpdateController? = null
    val controller: UpdateController
        get() = requireNotNull(instance) { "UpdateControllerHolder must be initialized first" }

    fun initialize(context: Context): UpdateController {
        return instance ?: UpdateController(context.applicationContext).also { instance = it }
    }

    override fun onCleared() {
        instance?.close()
        instance = null
        super.onCleared()
    }
}
