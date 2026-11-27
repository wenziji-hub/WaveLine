package com.waveline.timeline.update

data class RemoteReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val htmlUrl: String,
    val publishedDateLabel: String,
    val apkName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val isMandatory: Boolean = true
) {
    val hasApkAsset: Boolean
        get() = !apkDownloadUrl.isNullOrBlank()
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val checkedAtMillis: Long) : UpdateUiState
    data class Available(
        val release: RemoteReleaseInfo,
        val showDialog: Boolean
    ) : UpdateUiState

    data class Downloading(
        val release: RemoteReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class ReadyToInstall(
        val release: RemoteReleaseInfo,
        val apkFilePath: String
    ) : UpdateUiState

    data class Error(
        val message: String,
        val fallbackUrl: String? = null,
        val showDialog: Boolean = false,
        val pendingRelease: RemoteReleaseInfo? = null
    ) : UpdateUiState
}
