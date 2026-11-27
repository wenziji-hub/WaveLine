package com.waveline.timeline.update

object VersionComparator {
    private val VERSION_REGEX = Regex("""(\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?""")

    data class ParsedVersion(
        val numbers: List<Int>,
        val prerelease: String?
    )

    fun normalizeRepoSlug(raw: String): Pair<String, String>? {
        val cleaned = raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')

        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val validSegment = Regex("""^[A-Za-z0-9._-]+$""")
        if (!validSegment.matches(owner) || !validSegment.matches(repo)) return null
        return owner to repo
    }

    fun extractDisplayVersion(rawTag: String): String {
        val trimmed = rawTag.trim()
        val match = VERSION_REGEX.find(trimmed) ?: return trimmed.removePrefix("v").removePrefix("V")
        return match.value
    }

    fun parseVersion(raw: String): ParsedVersion {
        val match = VERSION_REGEX.find(raw.trim())
            ?: return ParsedVersion(numbers = listOf(0), prerelease = null)
        val nums = match.groupValues[1]
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
        val pre = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
        return ParsedVersion(numbers = nums, prerelease = pre)
    }

    /**
     * Returns > 0 if [remote] is newer than [local], 0 if equal, < 0 if older.
     */
    fun compare(remote: String, local: String): Int {
        val r = parseVersion(remote)
        val l = parseVersion(local)
        val maxLen = maxOf(r.numbers.size, l.numbers.size)
        for (i in 0 until maxLen) {
            val rv = r.numbers.getOrElse(i) { 0 }
            val lv = l.numbers.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        // Stable release > prerelease when numeric parts match
        return when {
            r.prerelease == null && l.prerelease == null -> 0
            r.prerelease == null -> 1
            l.prerelease == null -> -1
            else -> r.prerelease.compareTo(l.prerelease, ignoreCase = true)
        }
    }

    fun isNewer(remoteTag: String, currentVersionName: String): Boolean {
        return compare(remoteTag, currentVersionName) > 0
    }

    fun applyDownloadMirror(rawDownloadUrl: String, mirrorPrefix: String): String {
        val prefix = mirrorPrefix.trim()
        if (prefix.isEmpty()) return rawDownloadUrl
        if (rawDownloadUrl.startsWith(prefix, ignoreCase = true)) return rawDownloadUrl
        return "${prefix.trimEnd('/')}/$rawDownloadUrl"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(java.util.Locale.US, "%.2f MB", mb)
        } else {
            val kb = bytes.toDouble() / 1024.0
            String.format(java.util.Locale.US, "%.0f KB", kb)
        }
    }
}
