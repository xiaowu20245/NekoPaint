package io.github.xiaowu20245.nekopaint.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateCheckerTest {

    private fun release(
        tag: String,
        prerelease: Boolean = false,
        draft: Boolean = false,
        apkUrl: String = "https://github.com/xiaowu20245/NekoPaint/releases/download/$tag/NekoPaint-$tag.apk",
        apkSize: Long = 3_950_000L,
    ) = GitHubReleaseDto(
        tagName = tag,
        name = "NekoPaint $tag",
        body = "Release notes for $tag",
        draft = draft,
        prerelease = prerelease,
        htmlUrl = "https://github.com/xiaowu20245/NekoPaint/releases/tag/$tag",
        publishedAt = "2026-12-23T12:00:00Z",
        assets = listOf(
            GitHubReleaseAssetDto(
                name = "NekoPaint-$tag.apk",
                size = apkSize,
                browserDownloadUrl = apkUrl,
            ),
        ),
    )

    @Test
    fun selectsHighestAllowedReleaseIgnoringDraftsAndOlderTags() {
        val releases = listOf(
            release("v0.2.0-beta", prerelease = true, draft = true),
            release("v0.1.0-beta.2", prerelease = true),
            release("v0.1.2-beta", prerelease = true),
            release("v0.1.1-beta", prerelease = true),
        )

        val picked = AppUpdateChecker.selectBestUpdate(
            releases = releases,
            currentVersionName = "0.1.1-beta",
            includePreRelease = true,
        )

        assertEquals("0.1.2-beta", picked?.versionName)
        assertEquals("v0.1.2-beta", picked?.tagName)
        assertEquals(3_950_000L, picked?.apkSizeBytes)
    }

    @Test
    fun skipsPreReleasesWhenOptedOut() {
        val releases = listOf(
            release("v0.2.0-beta", prerelease = true),
            release("v0.1.1", prerelease = false),
        )

        val picked = AppUpdateChecker.selectBestUpdate(
            releases = releases,
            currentVersionName = "0.1.0",
            includePreRelease = false,
        )

        assertEquals("0.1.1", picked?.versionName)
    }

    @Test
    fun returnsNullWhenAlreadyUpToDateAndRejectsNonHttpsApk() {
        val upToDate = AppUpdateChecker.selectBestUpdate(
            releases = listOf(release("v0.1.1-beta", prerelease = true)),
            currentVersionName = "0.1.1-beta",
            includePreRelease = true,
        )
        assertNull(upToDate)

        val insecure = AppUpdateChecker.selectBestUpdate(
            releases = listOf(
                release(
                    tag = "v0.1.2-beta",
                    prerelease = true,
                    apkUrl = "http://insecure.example/app.apk",
                ),
            ),
            currentVersionName = "0.1.1-beta",
            includePreRelease = true,
        )
        assertEquals("0.1.2-beta", insecure?.versionName)
        assertNull(insecure?.apkDownloadUrl)
    }

    @Test
    fun sanitizesApkFileNameSafely() {
        assertEquals("NekoPaint-v0.1.2_beta.apk", AppUpdateManager.sanitizeApkFileName("NekoPaint-v0.1.2/beta.apk"))
        assertEquals("update.apk", AppUpdateManager.sanitizeApkFileName("update"))
    }
}
