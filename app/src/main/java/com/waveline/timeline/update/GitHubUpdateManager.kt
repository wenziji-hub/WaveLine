package com.waveline.timeline.update

import android.content.Context
import com.waveline.timeline.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class GitHubUpdateManager(private val context: Context) {
    private val appContext = context.applicationContext

    companion object {
        const val DEFAULT_REPO = "wenziji-hub/WaveLine"
        val MIRROR_PRESETS: List<Pair<String, String>> = listOf(
            "" to "直连 GitHub",
            "https://gh-proxy.com/" to "gh-proxy 加速",
            "https://ghfast.top/" to "ghfast 加速"
        )
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 6
    }

    sealed interface CheckResult {
        data class NewVersion(val release: RemoteReleaseInfo) : CheckResult
        data class AlreadyLatest(val latestTag: String?) : CheckResult
        data class Failure(val message: String, val fallbackUrl: String? = null) : CheckResult
    }

    suspend fun checkLatestRelease(
        repoInput: String,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): CheckResult = withContext(Dispatchers.IO) {
        val slug = VersionComparator.normalizeRepoSlug(repoInput)
            ?: return@withContext CheckResult.Failure(
                message = "仓库格式无效，请输入类似 wenziji-hub/WaveLine 的仓库路径"
            )

        val (owner, repo) = slug
        val releasesWebUrl = "https://github.com/$owner/$repo/releases"
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"

        try {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "WaveLine-Android/$currentVersionName")
            }

            try {
                val code = conn.responseCode
                when (code) {
                    200 -> {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val release = parseReleaseJson(body, releasesWebUrl)
                        if (VersionComparator.isNewer(release.tagName, currentVersionName)) {
                            CheckResult.NewVersion(release)
                        } else {
                            CheckResult.AlreadyLatest(release.tagName)
                        }
                    }
                    404 -> CheckResult.Failure(
                        message = "仓库 $owner/$repo 暂未发布正式 Release，请先在 GitHub Releases 上传新版 APK",
                        fallbackUrl = releasesWebUrl
                    )
                    403, 429 -> {
                        // Automatically fall back to GitHub web redirect + expanded_assets (zero API rate limit!)
                        checkLatestViaWebFallback(owner, repo, releasesWebUrl, currentVersionName)
                            ?: CheckResult.Failure(
                                message = "GitHub API 访问频率受限，请稍后重试或前往网页版查看",
                                fallbackUrl = releasesWebUrl
                            )
                    }
                    else -> {
                        checkLatestViaWebFallback(owner, repo, releasesWebUrl, currentVersionName)
                            ?: CheckResult.Failure(
                                message = "获取更新失败（HTTP $code），请检查仓库是否为公开仓库",
                                fallbackUrl = releasesWebUrl
                            )
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            checkLatestViaWebFallback(owner, repo, releasesWebUrl, currentVersionName)
                ?: CheckResult.Failure(
                    message = "连接 GitHub 失败：${e.localizedMessage ?: "网络不可达"}",
                    fallbackUrl = releasesWebUrl
                )
        }
    }

    /**
     * Rate-limit-free fallback when api.github.com returns HTTP 403/429 (common on shared VPN IPs):
     * 1) Follows the 302 redirect on `github.com/{owner}/{repo}/releases/latest` -> extracts exact tag `/releases/tag/{tag}`
     * 2) Fetches `github.com/{owner}/{repo}/releases/expanded_assets/{tag}` -> extracts the `.apk` download link
     */
    private fun checkLatestViaWebFallback(
        owner: String,
        repo: String,
        releasesWebUrl: String,
        currentVersionName: String
    ): CheckResult? {
        return runCatching {
            val latestWebUrl = "https://github.com/$owner/$repo/releases/latest"
            val conn = (URL(latestWebUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "WaveLine-Android/$currentVersionName")
            }
            val tagName = try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location").orEmpty()
                if (code in listOf(301, 302, 303, 307, 308) && location.contains("/releases/tag/")) {
                    location.substringAfter("/releases/tag/").substringBefore("?").substringBefore("#").trim()
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            } ?: return null

            if (tagName.isBlank()) return null
            if (!VersionComparator.isNewer(tagName, currentVersionName)) {
                return CheckResult.AlreadyLatest(tagName)
            }

            // Extract exact APK asset href from GitHub's lightweight expanded_assets HTML fragment
            val assetsUrl = "https://github.com/$owner/$repo/releases/expanded_assets/$tagName"
            val assetsHtml = (URL(assetsUrl).openConnection() as HttpURLConnection).run {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "WaveLine-Android/$currentVersionName")
                try {
                    if (responseCode == 200) inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
                } finally {
                    disconnect()
                }
            }

            val apkHref = extractApkHrefFromHtml(assetsHtml, owner, repo, tagName)
            val apkName = apkHref?.substringAfterLast("/") ?: "WaveLine-$tagName.apk"
            val apkUrl = apkHref?.let {
                if (it.startsWith("http", ignoreCase = true)) it else "https://github.com$it"
            } ?: "https://github.com/$owner/$repo/releases/download/$tagName/$apkName"

            val release = RemoteReleaseInfo(
                tagName = tagName,
                versionName = VersionComparator.extractDisplayVersion(tagName),
                releaseTitle = "曲流时间线 WaveLine $tagName",
                changelog = "检测到新版本 $tagName（已自动通过无 API 限流通道获取），请点击立即更新体验最新优化与修复。",
                htmlUrl = "https://github.com/$owner/$repo/releases/tag/$tagName",
                publishedDateLabel = "",
                apkName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = 0L,
                isMandatory = true
            )
            CheckResult.NewVersion(release)
        }.getOrNull()
    }

    internal fun extractApkHrefFromHtml(
        html: String,
        owner: String,
        repo: String,
        tagName: String
    ): String? {
        if (html.isBlank()) return null
        val regex = Regex("""href="([^"]*/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)
        val matches = regex.findAll(html).map { it.groupValues[1] }.toList()
        return matches.firstOrNull { !it.contains("unsigned", ignoreCase = true) }
            ?: matches.firstOrNull()
    }

    suspend fun downloadApk(
        release: RemoteReleaseInfo,
        mirrorPrefix: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val rawUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IOException("该版本 Release 未附带 APK 文件"))

        val effectiveUrl = VersionComparator.applyDownloadMirror(rawUrl, mirrorPrefix)
        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        // Clean previous cached updates so storage stays tidy
        updatesDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) runCatching { oldFile.delete() }
        }

        val safeName = (release.apkName ?: "WaveLine-${release.versionName}.apk")
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val tmpFile = File(updatesDir, "$safeName.download")
        val targetFile = File(updatesDir, safeName)

        var conn: HttpURLConnection? = null
        try {
            conn = openFollowingRedirects(effectiveUrl)
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("下载服务器返回错误（HTTP $code）")
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastEmitTime = 0L
            onProgress(0L, totalBytes)

            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 110L) {
                            lastEmitTime = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, totalBytes)

            // Integrity check: APK must be a valid ZIP container (magic bytes 0x50 0x4B "PK")
            if (tmpFile.length() < 1024L || !isValidZipMagic(tmpFile)) {
                tmpFile.delete()
                throw IOException("下载的文件不是有效的 APK 安装包（镜像可能返回了错误页面，请切换直连或更换加速源）")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            tmpFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 30_000
                setRequestProperty("User-Agent", "WaveLine-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("下载重定向地址为空")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("下载重定向次数过多")
    }

    private fun isValidZipMagic(file: File): Boolean {
        return runCatching {
            file.inputStream().use { stream ->
                val b0 = stream.read()
                val b1 = stream.read()
                b0 == 0x50 && b1 == 0x4B // 'P', 'K'
            }
        }.getOrDefault(false)
    }

    private fun parseReleaseJson(jsonText: String, fallbackHtmlUrl: String): RemoteReleaseInfo {
        val obj = JSONObject(jsonText)
        val tagName = obj.optString("tag_name", "").trim()
        val versionName = VersionComparator.extractDisplayVersion(tagName)
        val title = obj.optString("name", "").trim().ifEmpty { "WaveLine $tagName" }
        val body = obj.optString("body", "").trim().ifEmpty { "常规体验优化与问题修复。" }
        val htmlUrl = obj.optString("html_url", "").trim().ifEmpty { fallbackHtmlUrl }
        val publishedRaw = obj.optString("published_at", "")
        val publishedDateLabel = publishedRaw.take(10).ifBlank { "" }

        var chosenName: String? = null
        var chosenUrl: String? = null
        var chosenSize = 0L

        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    val isUnsigned = name.contains("unsigned", ignoreCase = true)
                    if (chosenUrl == null || (!isUnsigned && chosenName?.contains("unsigned", true) == true)) {
                        chosenName = name
                        chosenUrl = downloadUrl
                        chosenSize = asset.optLong("size", 0L)
                    }
                }
            }
        }

        val isOptional = body.contains("[可选更新]") || body.contains("[optional]", ignoreCase = true)

        return RemoteReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = title,
            changelog = body,
            htmlUrl = htmlUrl,
            publishedDateLabel = publishedDateLabel,
            apkName = chosenName,
            apkDownloadUrl = chosenUrl,
            apkSizeBytes = chosenSize,
            isMandatory = !isOptional
        )
    }
}
