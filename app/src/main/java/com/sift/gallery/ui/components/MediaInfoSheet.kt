package com.sift.gallery.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sift.gallery.domain.model.MediaMetadataDetail
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoSheet(
    detail: MediaMetadataDetail,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = LocalSiftColors.current
    val item = detail.item

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.heroCardBackground,
        contentColor = colors.heroCardContent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = if (item.isVideo) "Video Details" else "Photo Details",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.heroCardContent
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.heroCardMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = colors.subtleDivider)
            Spacer(modifier = Modifier.height(14.dp))

            InfoRow("Album", item.bucketName)
            InfoRow("Date", FormatUtils.formatDateTime(item.effectiveDateMs))
            InfoRow("Size", FormatUtils.formatBytes(item.sizeBytes))
            if (item.width > 0 && item.height > 0) {
                val mp = FormatUtils.formatMegapixels(item.width, item.height)
                val dimText = if (mp != null) "${item.width} x ${item.height} ($mp)" else "${item.width} x ${item.height}"
                InfoRow("Dimensions", dimText)
            }
            if (item.isVideo && item.durationMs > 0L) {
                InfoRow("Duration", FormatUtils.formatDuration(item.durationMs))
            }
            InfoRow("Format", item.mimeType)
            if (item.relativePath.isNotBlank()) {
                InfoRow("Folder", item.relativePath.trimEnd('/'))
            }

            val hasCameraInfo = detail.cameraModel != null || detail.aperture != null ||
                detail.shutterSpeed != null || detail.iso != null || detail.focalLength != null
            if (hasCameraInfo) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colors.subtleDivider)
                Spacer(modifier = Modifier.height(12.dp))
                detail.cameraModel?.let { InfoRow("Camera", it) }
                val exposureParts = listOfNotNull(detail.focalLength, detail.aperture, detail.shutterSpeed, detail.iso)
                if (exposureParts.isNotEmpty()) {
                    InfoRow("Capture", exposureParts.joinToString("  "))
                }
            }
            if (detail.hasLocationTag) {
                InfoRow("Location tag", "Present in file EXIF (kept local)")
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.heroCardMuted,
            modifier = Modifier.weight(0.36f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.heroCardContent,
            modifier = Modifier.weight(0.64f)
        )
    }
}
