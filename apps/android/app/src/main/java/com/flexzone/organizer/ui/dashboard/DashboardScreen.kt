package com.flexzone.organizer.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.model.InputFormats
import com.flexzone.organizer.ui.components.StatusChip
import com.flexzone.organizer.ui.schedule.timeRange

const val DASHBOARD_SCREEN_TAG = "dashboard_screen"

/** Future modules, shown as clearly labelled placeholders. Nothing here is implemented. */
private data class PlannedModule(@StringRes val title: Int, @StringRes val description: Int, val sprint: Int)

private val plannedModules = listOf(
    PlannedModule(R.string.module_warehouse, R.string.module_warehouse_desc, 3),
    PlannedModule(R.string.module_parcels, R.string.module_parcels_desc, 4),
    PlannedModule(R.string.module_zones, R.string.module_zones_desc, 5),
    PlannedModule(R.string.module_routes, R.string.module_routes_desc, 6),
    PlannedModule(R.string.module_deliveries, R.string.module_deliveries_desc, 7),
)

@Composable
fun DashboardRoute(viewModel: DashboardViewModel = hiltViewModel()) {
    val status by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    DashboardScreen(status = status, summary = summary)
}

@Composable
fun DashboardScreen(status: ConnectionStatus?, modifier: Modifier = Modifier, summary: TodaySummary? = null) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag(DASHBOARD_SCREEN_TAG),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                stringResource(R.string.dashboard_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.dashboard_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { TodayCard(summary) }
        item { StatusCard(status) }
        item {
            Text(
                stringResource(R.string.dashboard_modules_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
            )
        }
        items(plannedModules) { PlaceholderCard(it) }
    }
}

@Composable
private fun TodayCard(summary: TodaySummary?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.dashboard_next_shift), style = MaterialTheme.typography.titleMedium)
            val next = summary?.nextShift
            if (next == null) {
                Text(stringResource(R.string.dashboard_no_shift), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    listOf(InputFormats.format(next.workDate), next.timeRange()).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                )
                val labels = listOfNotNull(next.yardLabel, next.positionLabel, next.vehicleLabel).joinToString(" · ")
                if (labels.isNotEmpty()) Text(labels, style = MaterialTheme.typography.bodyMedium)
            }
            if (summary != null && summary.stopsTotal > 0) {
                Text(stringResource(R.string.dashboard_stops_today, summary.stopsDelivered, summary.stopsTotal), style = MaterialTheme.typography.bodyMedium)
            }
            if (summary != null && summary.checklistTotal > 0) {
                Text(
                    stringResource(R.string.dashboard_checklist_today, summary.checklistDone, summary.checklistTotal),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun StatusCard(status: ConnectionStatus?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.dashboard_status_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (status != null) StatusChip(status)
            }
            if (status != null) {
                LabeledValue(
                    stringResource(R.string.status_network_label),
                    stringResource(
                        if (status.network == NetworkState.ONLINE) R.string.status_online else R.string.status_offline,
                    ),
                )
                LabeledValue(
                    stringResource(R.string.status_sync_label),
                    when (val s = status.sync) {
                        SyncState.Idle -> stringResource(R.string.status_sync_idle)
                        is SyncState.Pending -> stringResource(R.string.status_sync_pending, s.count)
                        is SyncState.Error -> stringResource(R.string.status_sync_error, s.failedCount)
                    },
                )
            }
            Text(
                stringResource(R.string.status_sync_not_configured),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Row {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PlaceholderCard(module: PlannedModule) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(module.title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(module.description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.placeholder_badge, module.sprint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
