package io.github.xiaowu20245.nekopaint.core.model

/**
 * 从 GitHub Releases 解析得到的可更新版本信息。
 */
data class AppUpdateInfo(
    val versionName: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val isPreRelease: Boolean,
    val publishedAt: String,
)
