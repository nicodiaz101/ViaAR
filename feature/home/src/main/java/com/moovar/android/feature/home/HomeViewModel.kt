package com.moovar.android.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moovar.android.core.common.Result
import com.moovar.android.core.domain.model.Line
import com.moovar.android.core.domain.repository.AlertRepository
import com.moovar.android.core.domain.repository.LineRepository
import com.moovar.android.core.domain.usecase.GetLinesStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class HomeUiState(
    val lines: List<Line> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    getLinesStatusUseCase: GetLinesStatusUseCase,
    private val lineRepository: LineRepository,
    private val alertRepository: AlertRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = getLinesStatusUseCase()
        .map { result ->
            when (result) {
                is Result.Success -> HomeUiState(lines = result.data, isLoading = false, error = null)
                is Result.Error -> HomeUiState(error = result.message, isLoading = false)
                is Result.Loading -> HomeUiState(isLoading = true)
            }
        }
        .catch { e -> emit(HomeUiState(error = e.message, isLoading = false)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(isLoading = true)
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                lineRepository.refreshLines()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            try {
                alertRepository.refreshAlerts()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
}
