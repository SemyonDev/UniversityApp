package com.semyon.universityapp.feature.listing

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.listing.ui.theme.UniversityAppTheme
import kotlinx.coroutines.launch

@Composable
fun ListingRoute(
    viewModel: ListingViewModel,
    onNavigateToDetails: (University) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val errorMessages = DomainError.entries.associateWith { stringResource(it.toMessageRes()) }
    LaunchedEffect(Unit) {
        viewModel.handleIntent(ListingIntent.ScreenStarted)
    }

    // Gate effects to STARTED so nothing navigates from the background.
    // flowWithLifecycle (not repeatOnLifecycle) gates the same way without tripping the RepeatOnLifecycleWrongUsage lint.
    LaunchedEffect(lifecycleOwner) {
        viewModel.effect
            .flowWithLifecycle(lifecycleOwner.lifecycle, Lifecycle.State.STARTED)
            .collect { effect ->
                when (effect) {
                    is ListingEffect.NavigateToDetails ->
                        onNavigateToDetails(effect.university)
                    // showSnackbar suspends until dismissed - run it in a child coroutine so it can't hold up navigation effects behind it.
                    is ListingEffect.ShowError -> launch {
                        snackbarHostState.showSnackbar(errorMessages.getValue(effect.error))
                    }
                }
            }
    }

    UniversityAppTheme {
        ListingScreen(
            state = state,
            onUniversityClick = { university ->
                viewModel.handleIntent(ListingIntent.SelectUniversity(university))
            },
            onRetry = {
                viewModel.handleIntent(ListingIntent.LoadUniversities)
            },
            onRefresh = {
                viewModel.handleIntent(ListingIntent.RefreshUniversities)
            },
            snackbarHostState = snackbarHostState,
        )
    }
}
