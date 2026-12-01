package com.waveline.timeline.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import kotlin.math.roundToInt

@Composable
fun ZoomControlsPill(
    zoomScale: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onZoomIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val percent = (zoomScale * 100f).roundToInt()
    val isDarkHud = waveColors.canvasBackgroundTop.red * 0.3f + waveColors.canvasBackgroundTop.green * 0.59f + waveColors.canvasBackgroundTop.blue * 0.11f < 0.45f

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isDarkHud) androidx.compose.ui.graphics.Color(0xC21A2332) else androidx.compose.ui.graphics.Color(0xE0FFFFFF),
        border = BorderStroke(
            0.75.dp,
            if (isDarkHud) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f) else waveColors.cardBorder.copy(alpha = 0.70f)
        ),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(enabled = zoomScale > minZoom + 0.01f, onClick = onZoomOut)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "缩小曲线",
                    tint = if (zoomScale > minZoom + 0.01f) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(15.dp)
                )
            }

            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
                color = if (percent == 100) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onResetZoom)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(enabled = zoomScale < maxZoom - 0.01f, onClick = onZoomIn)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "放大曲线",
                    tint = if (zoomScale < maxZoom - 0.01f) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
