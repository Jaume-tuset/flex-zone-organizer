package com.flexzone.organizer.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.StatusIndicator
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.ui.theme.LocalStatusColors

const val STATUS_CHIP_TAG = "status_chip"

@Composable
fun StatusChip(status: ConnectionStatus, modifier: Modifier = Modifier) {
    val statusColors = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (status.indicator) {
        StatusIndicator.ONLINE -> statusColors.success to statusColors.onSuccess
        StatusIndicator.OFFLINE -> scheme.surfaceVariant to scheme.onSurfaceVariant
        StatusIndicator.SYNC_PENDING -> statusColors.warning to statusColors.onWarning
        StatusIndicator.SYNC_ERROR -> scheme.error to scheme.onError
    }
    val icon = when (status.indicator) {
        StatusIndicator.ONLINE -> Icons.Filled.CheckCircle
        StatusIndicator.OFFLINE -> Icons.Filled.Info
        StatusIndicator.SYNC_PENDING -> Icons.Filled.Refresh
        StatusIndicator.SYNC_ERROR -> Icons.Filled.Warning
    }
    val label = statusLabel(status)

    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(50),
        modifier = modifier.testTag(STATUS_CHIP_TAG),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = content)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun statusLabel(status: ConnectionStatus): String = when (val sync = status.sync) {
    is SyncState.Error -> stringResource(R.string.status_sync_error, sync.failedCount)
    is SyncState.Pending -> stringResource(R.string.status_sync_pending, sync.count)
    SyncState.Idle -> when (status.indicator) {
        StatusIndicator.ONLINE -> stringResource(R.string.status_online)
        else -> stringResource(R.string.status_offline)
    }
}
