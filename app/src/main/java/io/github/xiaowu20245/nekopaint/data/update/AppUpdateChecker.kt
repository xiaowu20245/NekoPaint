package io.github.xiaowu20245.nekopaint.data.update

import io.github.xiaowu20245.nekopaint.core.model.AppUpdateInfo
import io.github.xiaowu20245.nekopaint.core.update.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubReleaseAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

/**
 * 通过公开 GitHub Releases API 检查 NekoPaint 新版本。
 *
 * 仅发送只读 GET 请求，不携带任何设备标识或用户数据。
 */
internal class AppUpdateChecker(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val releasesApiUrl: String = DEFAULT_RELEASES_API_URL,
) {

    suspend fun fetchLatestUpdate(
        currentVersionName: String,
        includePreRelease: Boolean,
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(releasesApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NekoPaint/$currentVersionName")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val raw = response.body.string()
                if (raw.isBlank()) {
                    throw IOException("Empty response")
                }
                val releases = json.decodeFromString(
                    ListSerializer(GitHubReleaseDto.serializer()),
                    raw,
                )
                selectBestUpdate(
                    releases = releases,
                    currentVersionName = currentVersionName,
                    includePreRelease = includePreRelease,
                )
            }
        }
    }

    companion object {
        const val DEFAULT_RELEASES_API_URL =
            "https://api.github.com/repos/xiaowu20245/NekoPaint/releases?per_page=10"

        internal fun selectBestUpdate(
            releases: List<GitHubReleaseDto>,
            currentVersionName: String,
            includePreRelease: Boolean,
        ): AppUpdateInfo? {
            val currentVersion = AppVersion.parse(currentVersionName) ?: return null
            val best = releases
                .asSequence()
                .filterNot { it.draft }
                .mapNotNull { release ->
                    val parsed = AppVersion.parse(release.tagName) ?: return@mapNotNull null
                    val isPre = release.prerelease || parsed.isPreRelease
                    if (!includePreRelease && isPre) return@mapNotNull null
                    if (parsed <= currentVersion) return@mapNotNull null
                    parsed to release
                }
                .maxByOrNull { (version, _) -> version }
                ?.second
                ?: return null

            val apkAsset = best.assets.firstOrNull { asset ->
                asset.name.endsWith(".apk", ignoreCase = true) &&
                    asset.browserDownloadUrl.startsWith("https://", ignoreCase = true)
            }
            val cleanVersion = best.tagName.trim().removePrefix("v").removePrefix("V")
            return AppUpdateInfo(
                versionName = cleanVersion.ifBlank { best.tagName },
                tagName = best.tagName.trim(),
                title = best.name.trim().ifBlank { best.tagName.trim() },
                releaseNotes = best.body.trim(),
                htmlUrl = best.htmlUrl.trim(),
                apkDownloadUrl = apkAsset?.browserDownloadUrl?.trim()?.takeIf { it.isNotEmpty() },
                apkFileName = apkAsset?.name?.trim()?.takeIf { it.isNotEmpty() },
                apkSizeBytes = apkAsset?.size?.coerceAtLeast(0L) ?: 0L,
                isPreRelease = best.prerelease || (AppVersion.parse(best.tagName)?.isPreRelease == true),
                publishedAt = best.publishedAt.trim(),
            )
        }
    }
}
