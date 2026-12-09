package com.senorita.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.senorita.app.data.local.db.SyncIndicatorState
import com.senorita.app.data.local.db.SyncStatus
import com.senorita.app.data.local.db.SyncStatusSummary
import com.senorita.app.ui.theme.GoldAccent
import com.senorita.app.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncStatusHeaderChip(
    summary: SyncStatusSummary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val (label, icon, tint) = when (summary.state) {
        SyncIndicatorState.OFFLINE -> {
            val text = if (summary.pendingCount > 0) {
                "Offline (${summary.pendingCount})"
            } else {
                "Offline"
            }
            Triple(text, Icons.Filled.CloudOff, Color(0xFFFFCDD2))
        }
        SyncIndicatorState.SYNCING -> {
            Triple("Menyinkronkan...", Icons.Filled.CloudSync, Color(0xFFBBDEFB))
        }
        SyncIndicatorState.PENDING -> {
            Triple("Pending (${summary.pendingCount})", Icons.Filled.Schedule, Color(0xFFFFE082))
        }
        SyncIndicatorState.SYNCED -> {
            Triple("Tersinkron", Icons.Filled.CloudDone, Color(0xFFA5D6A7))
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
fun SyncStatusBanner(
    summary: SyncStatusSummary,
    modifier: Modifier = Modifier,
    onRefreshClick: (() -> Unit)? = null
) {
    val config = syncVisualConfig(summary)
    val lastSyncedLabel = summary.lastSyncedAt?.let { timestamp ->
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        "Terakhir tersinkron: ${formatter.format(Date(timestamp))}"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = config.containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = config.icon,
                contentDescription = config.title,
                tint = config.contentColor,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = config.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = config.contentColor
                )
                if (lastSyncedLabel != null) {
                    Text(
                        text = lastSyncedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = config.contentColor.copy(alpha = 0.8f)
                    )
                }
            }
            if (onRefreshClick != null) {
                IconButton(
                    onClick = onRefreshClick,
                    enabled = summary.state != SyncIndicatorState.SYNCING,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh data",
                        tint = config.contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OrderSyncChip(
    syncStatus: SyncStatus,
    modifier: Modifier = Modifier
) {
    val isPending = syncStatus != SyncStatus.SYNCED
    val containerColor = if (isPending) Color(0xFFFFF3E0) else Color(0xFFE8F5E9)
    val contentColor = if (isPending) Color(0xFFE65100) else Color(0xFF2E7D32)
    val label = when (syncStatus) {
        SyncStatus.SYNCED -> "Tersinkron"
        SyncStatus.PENDING_CREATE -> "Menunggu Sync"
        SyncStatus.PENDING_UPDATE -> "Update Pending"
        SyncStatus.PENDING_DELETE -> "Hapus Pending"
    }
    val icon = if (isPending) Icons.Filled.Schedule else Icons.Filled.CloudDone

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

private data class SyncBannerConfig(
    val title: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color
)

private fun syncVisualConfig(summary: SyncStatusSummary): SyncBannerConfig {
    return when (summary.state) {
        SyncIndicatorState.OFFLINE -> SyncBannerConfig(
            title = if (summary.pendingCount > 0) {
                "Mode Offline • ${summary.pendingCount} perubahan menunggu koneksi"
            } else {
                "Mode Offline • Menampilkan data tersimpan terakhir"
            },
            icon = Icons.Filled.CloudOff,
            containerColor = Color(0xFFFFEBEE),
            contentColor = Color(0xFFC62828)
        )
        SyncIndicatorState.SYNCING -> SyncBannerConfig(
            title = "Menyinkronkan & memperbarui data...",
            icon = Icons.Filled.CloudSync,
            containerColor = Color(0xFFE3F2FD),
            contentColor = Color(0xFF1565C0)
        )
        SyncIndicatorState.PENDING -> SyncBannerConfig(
            title = "Menunggu sinkronisasi otomatis (${summary.pendingCount} antrean)",
            icon = Icons.Filled.Schedule,
            containerColor = GoldAccent.copy(alpha = 0.18f),
            contentColor = Color(0xFFE65100)
        )
        SyncIndicatorState.SYNCED -> SyncBannerConfig(
            title = "Online • Data tersinkron dengan server",
            icon = Icons.Filled.CloudDone,
            containerColor = SuccessGreen.copy(alpha = 0.14f),
            contentColor = Color(0xFF2E7D32)
        )
    }
}
