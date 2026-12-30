package com.rud0lf.pocketsftp.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rud0lf.pocketsftp.core.api.AppSettingsState
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.SettingsGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val gateway: SettingsGateway,
) : ViewModel() {
    private val _state = MutableStateFlow(AppSettingsState())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = gateway.load()
        }
    }

    fun setShowHidden(show: Boolean) {
        _state.update { it.copy(showHiddenFiles = show) }
        viewModelScope.launch { gateway.setShowHiddenFiles(show) }
    }

    fun cycleConflictChoice() {
        val next = when (_state.value.defaultConflictChoice) {
            null -> ConflictChoice.KEEP_BOTH
            ConflictChoice.KEEP_BOTH -> ConflictChoice.SKIP
            ConflictChoice.SKIP -> ConflictChoice.REPLACE
            ConflictChoice.REPLACE -> null
        }
        _state.update { it.copy(defaultConflictChoice = next) }
        viewModelScope.launch { gateway.setDefaultConflictChoice(next) }
    }

    fun setCrashReporting(enabled: Boolean) {
        _state.update { it.copy(crashReportingEnabled = enabled) }
        viewModelScope.launch { gateway.setCrashReportingEnabled(enabled) }
    }
}
