package com.flexzone.organizer.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.domain.repository.ChecklistRepository
import com.flexzone.organizer.data.repository.StopsRepository
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.repository.ScheduleRepository
import com.flexzone.organizer.domain.usecase.ObserveConnectionStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Real local data only. [checklistTotal] = 0 means no enabled checklist items. */
data class TodaySummary(
    val nextShift: WorkSchedule?,
    val checklistDone: Int,
    val checklistTotal: Int,
    val stopsDelivered: Int = 0,
    val stopsTotal: Int = 0,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeConnectionStatus: ObserveConnectionStatusUseCase,
    schedules: ScheduleRepository,
    checklist: ChecklistRepository,
    stops: StopsRepository,
    clock: Clock,
) : ViewModel() {

    /** null until the first real value arrives; the UI never guesses a status. */
    val connectionStatus: StateFlow<ConnectionStatus?> = observeConnectionStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val today = LocalDate.now(clock)

    val summary: StateFlow<TodaySummary?> =
        combine(schedules.observeNext(today), checklist.observeDay(today), stops.observeDay(today)) { next, day, st ->
            TodaySummary(next, day.count { it.checked }, day.size, st.count { it.status == StopStatus.DELIVERED }, st.size)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
