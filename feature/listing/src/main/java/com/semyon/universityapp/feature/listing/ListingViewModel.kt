package com.semyon.universityapp.feature.listing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.usecase.LoadUniversitiesUseCase
import com.semyon.universityapp.core.domain.usecase.ObserveUniversitiesUseCase
import com.semyon.universityapp.core.domain.usecase.RefreshUniversitiesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ListingViewModel @Inject constructor(
    observeUniversitiesUseCase: ObserveUniversitiesUseCase,
    private val loadUniversitiesUseCase: LoadUniversitiesUseCase,
    private val refreshUniversitiesUseCase: RefreshUniversitiesUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(ListingState())
    val state: StateFlow<ListingState> = _state.asStateFlow()

    private val _effect = Channel<ListingEffect>(Channel.BUFFERED)
    val effect: Flow<ListingEffect> = _effect.receiveAsFlow()

    // keeps only the newest data, cancel fetch on a new request.
    private val fetchRequests = Channel<FetchRequest>(Channel.CONFLATED)
    private var initialLoadRequested = false

    init {
        observeUniversitiesUseCase()
            .onEach { list -> _state.update { it.copy(universities = list) } }
            .catch { _effect.send(ListingEffect.ShowError(DomainError.UNKNOWN)) }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            fetchRequests.receiveAsFlow().collectLatest { request ->
                when (request) {
                    FetchRequest.LOAD -> loadUniversities()
                    FetchRequest.REFRESH -> refreshUniversities()
                }
            }
        }
    }

    fun handleIntent(intent: ListingIntent) {
        when (intent) {
            ListingIntent.ScreenStarted -> {
                if (!initialLoadRequested) {
                    initialLoadRequested = true
                    fetchRequests.trySend(FetchRequest.LOAD)
                }
            }
            ListingIntent.LoadUniversities -> fetchRequests.trySend(FetchRequest.LOAD)
            ListingIntent.RefreshUniversities -> fetchRequests.trySend(FetchRequest.REFRESH)
            is ListingIntent.SelectUniversity -> viewModelScope.launch {
                _effect.send(ListingEffect.NavigateToDetails(intent.university))
            }
        }
    }

    private suspend fun loadUniversities() = runFetch(FetchState.Loading) {
        when (val result = loadUniversitiesUseCase()) {
            is DomainResult.Success -> applySuccess(result.data)
            is DomainResult.Error -> _state.update {
                it.copy(fetchState = FetchState.Failed(result.error), hasLoadedOnce = true)
            }
        }
    }

    private suspend fun refreshUniversities() = runFetch(FetchState.Refreshing) {
        when (val result = refreshUniversitiesUseCase()) {
            is DomainResult.Success -> applySuccess(result.data)
            is DomainResult.Error -> {
                _state.update { it.copy(fetchState = FetchState.Idle, hasLoadedOnce = true) }
                _effect.send(ListingEffect.ShowError(result.error))
            }
        }
    }

    private fun applySuccess(origin: DataOrigin) = _state.update {
        it.copy(
            fetchState = FetchState.Idle,
            isStale = origin == DataOrigin.CACHE,
            hasLoadedOnce = true,
        )
    }

    private suspend fun runFetch(inFlight: FetchState, block: suspend () -> Unit) {
        _state.update { it.copy(fetchState = inFlight) }
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(fetchState = FetchState.Idle) }
            _effect.send(ListingEffect.ShowError(DomainError.UNKNOWN))
        }
    }

    private enum class FetchRequest { LOAD, REFRESH }
}
