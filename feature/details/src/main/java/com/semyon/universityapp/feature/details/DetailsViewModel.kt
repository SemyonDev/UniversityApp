package com.semyon.universityapp.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.details.mapper.toDomain
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    companion object {
        internal const val EXTRA_UNIVERSITY = "extra_university"
    }

    private val university: University = requireNotNull(
        savedStateHandle.get<UniversityParcel>(EXTRA_UNIVERSITY)?.toDomain()
    ) { "DetailsViewModel requires $EXTRA_UNIVERSITY in SavedStateHandle" }

    private val _state = MutableStateFlow(DetailsState(university = university))
    val state: StateFlow<DetailsState> = _state.asStateFlow()

    private val _effect = Channel<DetailsEffect>(Channel.BUFFERED)
    val effect: Flow<DetailsEffect> = _effect.receiveAsFlow()

    fun handleIntent(intent: DetailsIntent) {
        when (intent) {
            // This screen never fetches - Refresh just closes it and asks the listing to reload.
            DetailsIntent.Refresh -> viewModelScope.launch {
                _effect.send(DetailsEffect.RefreshAndGoBack)
            }
        }
    }
}
