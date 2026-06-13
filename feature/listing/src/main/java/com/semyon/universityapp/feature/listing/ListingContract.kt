package com.semyon.universityapp.feature.listing

import androidx.compose.runtime.Immutable
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.model.University

sealed interface ListingIntent {
    //the ViewModel only acts on the first intent.
    data object ScreenStarted : ListingIntent
    data object LoadUniversities : ListingIntent
    data object RefreshUniversities : ListingIntent
    data class SelectUniversity(val university: University) : ListingIntent
}

// @Immutable so the Compose compiler can skip
// University is stable via compose_stability.conf
// (clean JVM domain module cannot have annotation @Immutable)
@Immutable
data class ListingState(
    val universities: List<University> = emptyList(),
    val fetchState: FetchState = FetchState.Idle,
    // Showing cached data the network hasn't confirmed.
    val isStale: Boolean = false,
    val hasLoadedOnce: Boolean = false,
)

@Immutable
sealed interface FetchState {
    data object Idle : FetchState
    data object Loading : FetchState
    data object Refreshing : FetchState
    data class Failed(val error: DomainError) : FetchState
}

sealed interface ListingEffect {
    data class NavigateToDetails(val university: University) : ListingEffect
    data class ShowError(val error: DomainError) : ListingEffect
}
