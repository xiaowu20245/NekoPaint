package io.github.xiaowu20245.nekopaint.core.update

/**
 * 语义化版本（SemVer 2.0.0）解析与比较工具。
 *
 * 支持 `v0.1.0-beta`、`0.1.0-beta.2`、`0.1.1-beta`、`1.0.0` 等格式：
 * - 正式版高于同主次修订号的预发布版（`0.1.1 > 0.1.1-beta.2`）；
 * - 预发布段逐段比较，纯数字段按数值比较（`beta.10 > beta.2`），段数更多更高（`beta.2 > beta`）。
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<AppVersion> {

    val isPreRelease: Boolean
        get() = preRelease.isNotEmpty()

    override fun compareTo(other: AppVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val selfPre = preRelease
        val otherPre = other.preRelease
        if (selfPre.isEmpty() && otherPre.isEmpty()) return 0
        if (selfPre.isEmpty()) return 1
        if (otherPre.isEmpty()) return -1

        val count = minOf(selfPre.size, otherPre.size)
        for (index in 0 until count) {
            val left = selfPre[index]
            val right = otherPre[index]
            if (left == right) continue
            val leftNum = left.toLongOrNull()
            val rightNum = right.toLongOrNull()
            return when {
                leftNum != null && rightNum != null -> leftNum.compareTo(rightNum)
                leftNum != null -> -1
                rightNum != null -> 1
                else -> left.compareTo(right, ignoreCase = true)
            }
        }
        return selfPre.size.compareTo(otherPre.size)
    }

    companion object {
        private val VersionRegex = Regex(
            pattern = """^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""",
        )

        fun parse(raw: String?): AppVersion? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val match = VersionRegex.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].ifEmpty { "0" }.toIntOrNull() ?: return null
            val preRaw = match.groupValues[4]
            val pre = if (preRaw.isEmpty()) {
                emptyList()
            } else {
                preRaw.split('.').filter { it.isNotEmpty() }
            }
            return AppVersion(
                major = major,
                minor = minor,
                patch = patch,
                preRelease = pre,
            )
        }
    }
}
