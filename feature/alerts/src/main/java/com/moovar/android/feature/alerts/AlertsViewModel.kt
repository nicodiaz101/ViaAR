package com.moovar.android.feature.alerts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moovar.android.core.common.Result
import com.moovar.android.core.domain.model.ServiceAlert
import com.moovar.android.core.domain.repository.AlertRepository
import com.moovar.android.core.domain.usecase.GetAlertsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AlertsUiState(
    val lineId: String? = null,
    val lineName: String? = null,
    val allAlerts: List<ServiceAlert> = emptyList(),
    val filteredAlerts: List<ServiceAlert> = emptyList(),
    val filterQuery: String = "",
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class AlertsViewModel @Inject constructor(
    getAlertsUseCase: GetAlertsUseCase,
    private val alertRepository: AlertRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val lineId: String? = savedStateHandle["lineId"]

    private val lineName: String? = when (lineId) {
        "roca" -> "Línea Roca"
        "sarmiento" -> "Línea Sarmiento"
        "mitre" -> "Línea Mitre"
        "san_martin" -> "Línea San Martín"
        "belgrano_sur" -> "Línea Belgrano Sur"
        "tren_costa" -> "Tren de la Costa"
        else -> null
    }

    private val _filterQuery = MutableStateFlow("")

    val uiState: StateFlow<AlertsUiState> = combine(
        getAlertsUseCase(lineId),
        _filterQuery
    ) { result, query ->
        when (result) {
            is Result.Success -> {
                val data = result.data
                AlertsUiState(
                    lineId = lineId,
                    lineName = lineName,
                    allAlerts = data,
                    filteredAlerts = if (query.isEmpty()) data else data.filter {
                        it.title.contains(query, ignoreCase = true) ||
                            it.description.contains(query, ignoreCase = true)
                    },
                    filterQuery = query,
                    isLoading = false,
                    error = null
                )
            }
            is Result.Error -> AlertsUiState(
                lineId = lineId,
                lineName = lineName,
                filterQuery = query,
                isLoading = false,
                error = result.message
            )
            is Result.Loading -> AlertsUiState(
                lineId = lineId,
                lineName = lineName,
                filterQuery = query,
                isLoading = true
            )
        }
    }
        .catch { e ->
            emit(
                AlertsUiState(
                    lineId = lineId,
                    lineName = lineName,
                    filterQuery = _filterQuery.value,
                    isLoading = false,
                    error = e.message
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AlertsUiState(lineId = lineId, lineName = lineName, isLoading = true)
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                alertRepository.refreshAlerts()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _filterQuery.value = query
    }
}
