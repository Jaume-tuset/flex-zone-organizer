package com.flexzone.organizer.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.usecase.ObserveConnectionStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeConnectionStatus: ObserveConnectionStatusUseCase,
) : ViewModel() {

    /** null until the first real value arrives; the UI never guesses a status. */
    val connectionStatus: StateFlow<ConnectionStatus?> = observeConnectionStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
