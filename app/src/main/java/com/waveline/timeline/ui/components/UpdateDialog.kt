package com.waveline.timeline.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.waveline.timeline.BuildConfig
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.update.ApkInstaller
import com.waveline.timeline.update.GitHubUpdateManager
import com.waveline.timeline.update.RemoteReleaseInfo
import com.waveline.timeline.update.UpdateUiState
import com.waveline.timeline.update.VersionComparator
import java.io.File

@Composable
fun UpdateDialog(
    updateState: UpdateUiState,
    currentMirrorPrefix: String,
    onSelectMirror: (String) -> Unit,
    onStartDownload: (RemoteReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val waveColors = LocalWaveLineColors.current

    when (updateState) {
        is UpdateUiState.Available -> {
            if (!updateState.showDialog) return
            val release = updateState.release
            val mandatory = release.isMandatory

            AlertDialog(
                onDismissRequest = { if (!mandatory) onDismiss() },
                properties = DialogProperties(
                    dismissOnBackPress = !mandatory,
                    dismissOnClickOutside = !mandatory
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = if (mandatory) waveColors.deadlineNodeColor else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (mandatory) "发现新版本，请立即更新" else "发现新版本",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (mandatory) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = waveColors.deadlineNodeColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "必更",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = waveColors.deadlineNodeColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Version diff pill
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "v${release.versionName}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (release.apkSizeBytes > 0L) {
                                    Text(
                                        text = VersionComparator.formatFileSize(release.apkSizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (release.publishedDateLabel.isNotBlank()) {
                            Text(
                                text = "${release.releaseTitle} · 发布于 ${release.publishedDateLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Changelog box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 156.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = release.changelog,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Inline download channel switcher so users can pick a fast mirror even during mandatory updates!
                        if (release.hasApkAsset) {
                            InlineMirrorSelector(
                                currentMirrorPrefix = currentMirrorPrefix,
                                onSelectMirror = onSelectMirror
                            )
                        } else {
                            Text(
                                text = "提示：该 Release 暂未上传 .apk 附件，请前往 GitHub 网页查看。",
                                style = MaterialTheme.typography.labelSmall,
                                color = waveColors.soonColor
                            )
                        }
                    }
                },
                confirmButton = {
                    if (release.hasApkAsset) {
                        Button(
                            onClick = { onStartDownload(release) },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("立即更新")
                        }
                    } else {
                        Button(
                            onClick = { ApkInstaller.openUrlInBrowser(context, release.htmlUrl) },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("前往下载")
                        }
                    }
                },
                dismissButton = {
                    if (mandatory) {
                        TextButton(
                            onClick = { ApkInstaller.openUrlInBrowser(context, release.htmlUrl) }
                        ) {
                            Text("浏览器下载")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { onIgnoreVersion(release.tagName) }) {
                                Text("跳过此版", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = onDismiss) {
                                Text("稍后")
                            }
                        }
                    }
                }
            )
        }

        is UpdateUiState.Downloading -> {
            val progress = updateState.progress
            val percentText = progress?.let { "${(it * 100).toInt()}%" } ?: "下载中..."
            val downloadedLabel = VersionComparator.formatFileSize(updateState.downloadedBytes)
            val totalLabel = if (updateState.totalBytes > 0L) {
                VersionComparator.formatFileSize(updateState.totalBytes)
            } else {
                "未知大小"
            }

            AlertDialog(
                onDismissRequest = { /* Keep active download visible */ },
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                ),
                title = {
                    Text(
                        text = "正在下载 v${updateState.release.versionName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$downloadedLabel / $totalLabel",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = percentText,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                confirmButton = {
                    OutlinedButton(
                        onClick = { ApkInstaller.openUrlInBrowser(context, updateState.release.htmlUrl) },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text("改用浏览器")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancelDownload) {
                        Text("取消下载", color = waveColors.overdueColor)
                    }
                }
            )
        }

        is UpdateUiState.ReadyToInstall -> {
            val mandatory = updateState.release.isMandatory
            val apkFile = remember(updateState.apkFilePath) { File(updateState.apkFilePath) }
            var canInstall by remember { mutableStateOf(ApkInstaller.canRequestPackageInstalls(context)) }
            var autoTriggered by remember(updateState.apkFilePath) { mutableStateOf(false) }

            val installPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                val allowed = ApkInstaller.canRequestPackageInstalls(context)
                canInstall = allowed
                if (allowed) {
                    val launched = ApkInstaller.launchInstall(context, apkFile)
                    if (!launched) {
                        onShowMessage("无法唤起系统安装器，请检查安装包是否完整")
                    }
                }
            }

            LaunchedEffect(updateState.apkFilePath) {
                if (!autoTriggered && canInstall) {
                    autoTriggered = true
                    ApkInstaller.launchInstall(context, apkFile)
                }
            }

            AlertDialog(
                onDismissRequest = { if (!mandatory) onDismiss() },
                properties = DialogProperties(
                    dismissOnBackPress = !mandatory,
                    dismissOnClickOutside = !mandatory
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        tint = waveColors.startNodeColor,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = if (mandatory) "请完成安装新版本" else "安装包已就绪",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "v${updateState.release.versionName} 安装包已下载完成（${VersionComparator.formatFileSize(apkFile.length())}）。",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!canInstall) {
                            Text(
                                text = "首次应用内更新需要在系统设置中允许「曲流时间线」安装未知应用，开启后将自动进入安装界面。",
                                style = MaterialTheme.typography.bodySmall,
                                color = waveColors.soonColor
                            )
                        } else {
                            Text(
                                text = "点击下方按钮即可覆盖升级，原有时间线数据与分类会完整保留。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (ApkInstaller.canRequestPackageInstalls(context)) {
                                val launched = ApkInstaller.launchInstall(context, apkFile)
                                if (!launched) {
                                    onShowMessage("无法打开安装器，请重试")
                                }
                            } else {
                                installPermLauncher.launch(ApkInstaller.createInstallPermissionIntent(context))
                            }
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (canInstall) "立即安装" else "授权并安装")
                    }
                },
                dismissButton = {
                    if (!mandatory) {
                        TextButton(onClick = onDismiss) {
                            Text("关闭")
                        }
                    } else {
                        TextButton(
                            onClick = { ApkInstaller.openUrlInBrowser(context, updateState.release.htmlUrl) }
                        ) {
                            Text("浏览器下载")
                        }
                    }
                }
            )
        }

        is UpdateUiState.Error -> {
            if (!updateState.showDialog) return
            val pendingRelease = updateState.pendingRelease
            val mandatory = pendingRelease?.isMandatory == true

            AlertDialog(
                onDismissRequest = { if (!mandatory) onDismiss() },
                properties = DialogProperties(
                    dismissOnBackPress = !mandatory,
                    dismissOnClickOutside = !mandatory
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = waveColors.overdueColor,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = { Text(if (mandatory) "下载受阻，请切换线路重试" else "更新检查提示", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (pendingRelease != null) {
                            InlineMirrorSelector(
                                currentMirrorPrefix = currentMirrorPrefix,
                                onSelectMirror = onSelectMirror
                            )
                        }
                    }
                },
                confirmButton = {
                    if (pendingRelease != null && pendingRelease.hasApkAsset) {
                        Button(
                            onClick = { onStartDownload(pendingRelease) },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("重新下载")
                        }
                    } else if (!updateState.fallbackUrl.isNullOrBlank()) {
                        Button(
                            onClick = {
                                ApkInstaller.openUrlInBrowser(context, updateState.fallbackUrl)
                                if (!mandatory) onDismiss()
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("打开 GitHub")
                        }
                    } else {
                        Button(onClick = onDismiss, shape = RoundedCornerShape(999.dp)) {
                            Text("知道了")
                        }
                    }
                },
                dismissButton = {
                    if (!updateState.fallbackUrl.isNullOrBlank() && pendingRelease != null) {
                        TextButton(
                            onClick = { ApkInstaller.openUrlInBrowser(context, updateState.fallbackUrl) }
                        ) {
                            Text("浏览器下载")
                        }
                    } else if (!mandatory && !updateState.fallbackUrl.isNullOrBlank()) {
                        TextButton(onClick = onDismiss) {
                            Text("关闭")
                        }
                    }
                }
            )
        }

        else -> Unit
    }
}

@Composable
private fun InlineMirrorSelector(
    currentMirrorPrefix: String,
    onSelectMirror: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "下载线路（慢或失败时可切换加速源）：",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GitHubUpdateManager.MIRROR_PRESETS.forEach { (prefix, label) ->
                FilterChip(
                    selected = currentMirrorPrefix.trim() == prefix,
                    onClick = { onSelectMirror(prefix) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }
}
