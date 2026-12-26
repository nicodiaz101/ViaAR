package com.moovar.android.feature.favorites

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moovar.android.core.domain.model.FavoriteRoute
import com.moovar.android.core.domain.repository.FavoriteRouteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class FavoritesUiState(
    val favorites: List<FavoriteRoute> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val favoriteRouteRepository: FavoriteRouteRepository
) : ViewModel() {

    val uiState: StateFlow<FavoritesUiState> = favoriteRouteRepository.observeFavorites()
        .map { list -> FavoritesUiState(favorites = list, isLoading = false) }
        .catch { emit(FavoritesUiState(isLoading = false)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FavoritesUiState()
        )

    fun removeFavorite(route: FavoriteRoute) {
        viewModelScope.launch {
            favoriteRouteRepository.deleteFavoriteById(route.id)
        }
    }
}
