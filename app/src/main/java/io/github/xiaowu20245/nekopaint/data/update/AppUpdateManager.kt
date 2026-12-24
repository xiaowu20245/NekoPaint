package io.github.xiaowu20245.nekopaint.data.update

import android.content.Context
import io.github.xiaowu20245.nekopaint.BuildConfig
import io.github.xiaowu20245.nekopaint.core.datastore.SettingsStore
import io.github.xiaowu20245.nekopaint.core.model.AppUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState

    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateDownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class ReadyToInstall(
        val filePath: String,
        val versionName: String,
    ) : AppUpdateDownloadState

    data class Failed(
        val reason: String,
    ) : AppUpdateDownloadState
}

sealed interface AppUpdateCheckNotice {
    data object UpToDate : AppUpdateCheckNotice
    data class Failed(val reason: String) : AppUpdateCheckNotice
}

data class AppUpdateUiState(
    val checking: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val dialogVisible: Boolean = false,
    val downloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
    val manualCheckNotice: AppUpdateCheckNotice? = null,
)

/**
 * 应用内更新管理器（单例）：协调启动静默检查（24h 冷却）、手动检查、
 * OkHttp 流式下载 APK 与缓存清理，确保跨页面导航不中断下载。
 */
class AppUpdateManager(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    baseOkHttpClient: OkHttpClient,
    json: Json,
    private val settingsStore: SettingsStore,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) {
    private val apiHttpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(API_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(API_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    private val downloadHttpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(API_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(DOWNLOAD_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val checker = AppUpdateChecker(apiHttpClient, json)

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    private var autoCheckStarted = false

    /**
     * 启动后静默检查更新：遵守用户开关与 24 小时冷却间隔，离线或访问失败静默忽略。
     */
    fun checkAutomaticallyIfDue() {
        if (autoCheckStarted) return
        autoCheckStarted = true
        appScope.launch {
            val enabled = runCatching { settingsStore.autoCheckUpdates.first() }.getOrDefault(true)
            if (!enabled) return@launch
            val lastChecked = runCatching { settingsStore.lastUpdateCheckAt.first() }.getOrDefault(0L)
            val now = nowProvider()
            if (lastChecked > 0L && now - lastChecked < AUTO_CHECK_COOLDOWN_MS) return@launch

            val result = checker.fetchLatestUpdate(
                currentVersionName = currentVersionName,
                includePreRelease = true,
            )
            val update = result.getOrNull()
            if (result.isSuccess) {
                runCatching { settingsStore.setLastUpdateCheckAt(now) }
            }
            if (update == null) return@launch
            val ignoredTag = runCatching { settingsStore.ignoredUpdateTag.first() }.getOrNull()
            _state.update { current ->
                current.copy(
                    availableUpdate = update,
                    dialogVisible = current.dialogVisible || update.tagName != ignoredTag,
                )
            }
        }
    }

    /**
     * 用户在「关于」页主动点击检查更新：不受 24h 冷却与已忽略版本限制。
     */
    fun checkManually() {
        if (_state.value.checking) return
        appScope.launch {
            _state.update { it.copy(checking = true, manualCheckNotice = null) }
            val result = checker.fetchLatestUpdate(
                currentVersionName = currentVersionName,
                includePreRelease = true,
            )
            result.onSuccess { update ->
                runCatching { settingsStore.setLastUpdateCheckAt(nowProvider()) }
                if (update != null) {
                    _state.update { current ->
                        val resetDownload = current.availableUpdate?.tagName != update.tagName
                        current.copy(
                            checking = false,
                            availableUpdate = update,
                            dialogVisible = true,
                            downloadState = if (resetDownload && downloadJob?.isActive != true) {
                                AppUpdateDownloadState.Idle
                            } else {
                                current.downloadState
                            },
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            checking = false,
                            availableUpdate = null,
                            manualCheckNotice = AppUpdateCheckNotice.UpToDate,
                        )
                    }
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        checking = false,
                        manualCheckNotice = AppUpdateCheckNotice.Failed(
                            error.message?.takeIf { msg -> msg.isNotBlank() } ?: error.javaClass.simpleName,
                        ),
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_state.value.availableUpdate != null) {
            _state.update { it.copy(dialogVisible = true) }
        }
    }

    fun dismissDialog() {
        _state.update { it.copy(dialogVisible = false) }
    }

    fun ignoreCurrentUpdate() {
        val tag = _state.value.availableUpdate?.tagName ?: return
        appScope.launch {
            runCatching { settingsStore.setIgnoredUpdateTag(tag) }
        }
        _state.update { it.copy(dialogVisible = false) }
    }

    fun consumeManualCheckNotice() {
        _state.update { it.copy(manualCheckNotice = null) }
    }

    fun startDownload(update: AppUpdateInfo) {
        val url = update.apkDownloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        if (url == null) {
            _state.update {
                it.copy(downloadState = AppUpdateDownloadState.Failed("该版本未提供 HTTPS APK 直链"))
            }
            return
        }
        if (downloadJob?.isActive == true) return

        val updatesDir = File(appContext.cacheDir, UPDATES_DIR_NAME)
        val safeName = sanitizeApkFileName(update.apkFileName ?: "NekoPaint-${update.versionName}.apk")
        val targetFile = File(updatesDir, safeName)
        if (targetFile.exists() &&
            targetFile.length() > 0L &&
            (update.apkSizeBytes <= 0L || targetFile.length() == update.apkSizeBytes)
        ) {
            _state.update {
                it.copy(
                    downloadState = AppUpdateDownloadState.ReadyToInstall(
                        filePath = targetFile.absolutePath,
                        versionName = update.versionName,
                    ),
                )
            }
            return
        }

        downloadJob = appScope.launch {
            _state.update {
                it.copy(
                    downloadState = AppUpdateDownloadState.Downloading(
                        downloadedBytes = 0L,
                        totalBytes = update.apkSizeBytes,
                    ),
                )
            }
            val partFile = File(updatesDir, "$safeName.part")
            try {
                withContext(Dispatchers.IO) {
                    if (!updatesDir.exists()) updatesDir.mkdirs()
                    // 清理旧版本缓存包，只保留当前目标更新包。
                    updatesDir.listFiles().orEmpty().forEach { existing ->
                        if (existing.name != targetFile.name) {
                            runCatching { existing.delete() }
                        }
                    }

                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "NekoPaint/$currentVersionName")
                        .get()
                        .build()
                    val call = downloadHttpClient.newCall(request)
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("HTTP ${response.code}")
                        }
                        val body = response.body
                        val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
                        var downloaded = 0L
                        var lastEmitAt = 0L
                        val buffer = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                while (true) {
                                    if (!isActive) throw CancellationException("Download cancelled")
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitAt >= PROGRESS_THROTTLE_MS ||
                                        (totalBytes > 0L && downloaded >= totalBytes)
                                    ) {
                                        lastEmitAt = now
                                        _state.update {
                                            it.copy(
                                                downloadState = AppUpdateDownloadState.Downloading(
                                                    downloadedBytes = downloaded,
                                                    totalBytes = totalBytes,
                                                ),
                                            )
                                        }
                                    }
                                }
                                output.flush()
                            }
                        }
                        if (downloaded <= 0L || (totalBytes > 0L && downloaded < totalBytes)) {
                            throw IOException("下载文件不完整")
                        }
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                }
                _state.update {
                    it.copy(
                        downloadState = AppUpdateDownloadState.ReadyToInstall(
                            filePath = targetFile.absolutePath,
                            versionName = update.versionName,
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                runCatching { partFile.delete() }
                _state.update { it.copy(downloadState = AppUpdateDownloadState.Idle) }
                throw cancelled
            } catch (throwable: Throwable) {
                runCatching { partFile.delete() }
                _state.update {
                    it.copy(
                        downloadState = AppUpdateDownloadState.Failed(
                            throwable.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: throwable.javaClass.simpleName,
                        ),
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.update { it.copy(downloadState = AppUpdateDownloadState.Idle) }
    }

    companion object {
        private const val AUTO_CHECK_COOLDOWN_MS = 24L * 60L * 60L * 1000L
        private const val API_CONNECT_TIMEOUT_SECONDS = 12L
        private const val API_READ_TIMEOUT_SECONDS = 20L
        private const val DOWNLOAD_READ_TIMEOUT_SECONDS = 60L
        private const val PROGRESS_THROTTLE_MS = 100L
        private const val UPDATES_DIR_NAME = "updates"

        internal fun sanitizeApkFileName(raw: String): String {
            val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
            return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
        }
    }
}
