package com.semyon.universityapp.feature.listing

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.listing.ui.theme.UniversityAppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingScreen(
    state: ListingState,
    onUniversityClick: (University) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.listing_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.fetchState is FetchState.Refreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fetchState = state.fetchState
            when {
                fetchState is FetchState.Loading && state.universities.isEmpty() -> {
                    ScrollableCentered {
                        CircularProgressIndicator(
                            modifier = Modifier.testTag(ListingTestTags.LOADING),
                        )
                    }
                }
                fetchState is FetchState.Failed && state.universities.isEmpty() -> {
                    ScrollableCentered {
                        ErrorContent(
                            message = stringResource(fetchState.error.toMessageRes()),
                            onRetry = onRetry,
                        )
                    }
                }
                else -> {
                    UniversityListContent(
                        universities = state.universities,
                        isLoading = fetchState is FetchState.Loading,
                        isStale = state.isStale,
                        showEmptyMessage = state.hasLoadedOnce &&
                            !state.isStale &&
                            fetchState is FetchState.Idle,
                        onUniversityClick = onUniversityClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrollableCentered(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Single-item LazyColumn, not a Box: PullToRefreshBox only gets the pull gesture from a
    // scrollable child, so this keeps swipe-to-refresh working on the full-screen error state.
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            Box(
                modifier = Modifier.fillParentMaxSize(),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

@Composable
private fun UniversityListContent(
    universities: List<University>,
    isLoading: Boolean,
    isStale: Boolean,
    showEmptyMessage: Boolean,
    onUniversityClick: (University) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (isStale && universities.isNotEmpty()) {
            OfflineBanner()
        }
        Box(modifier = Modifier.fillMaxSize()) {
            if (universities.isEmpty()) {
                if (showEmptyMessage) {
                    Text(
                        text = stringResource(R.string.listing_empty),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                            .testTag(ListingTestTags.EMPTY),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ListingTestTags.LIST),
                ) {
                    items(
                        items = universities,
                        // Cache row id, the only guaranteed-unique key (the API has duplicate records).
                        key = { it.id },
                    ) { university ->
                        UniversityListItem(
                            university = university,
                            onClick = { onUniversityClick(university) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.listing_offline_cached),
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(ListingTestTags.OFFLINE_BANNER),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun UniversityListItem(
    university: University,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val location = listOfNotNull(university.stateProvince, university.country)
        .joinToString(", ")
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        headlineContent = {
            Text(
                text = university.name,
                style = MaterialTheme.typography.titleSmall,
            )
        },
        // slot reserves a two-line row even when blank.
        supportingContent = if (location.isBlank()) null else {
            {
                Text(
                    text = location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
        },
    )
}

@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.listing_error_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.listing_action_retry))
        }
    }
}

private val previewUniversities = listOf(
    University(
        id = 1,
        name = "Khalifa University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Abu Dhabi",
        domains = listOf("ku.ac.ae"),
        webPages = listOf("https://www.ku.ac.ae"),
    ),
    University(
        id = 2,
        name = "United Arab Emirates University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = null,
        domains = listOf("uaeu.ac.ae"),
        webPages = listOf("https://www.uaeu.ac.ae"),
    ),
)

@Composable
private fun ListingScreenPreview(state: ListingState) {
    UniversityAppTheme {
        ListingScreen(
            state = state,
            onUniversityClick = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ListingScreenDefaultPreview() {
    ListingScreenPreview(state = ListingState())
}

@Preview(showBackground = true, name = "Content – light")
@Preview(showBackground = true, name = "Content – dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ListingScreenContentPreview() {
    ListingScreenPreview(
        state = ListingState(universities = previewUniversities, hasLoadedOnce = true),
    )
}

@Preview(showBackground = true)
@Composable
private fun ListingScreenLoadingPreview() {
    ListingScreenPreview(state = ListingState(fetchState = FetchState.Loading))
}

@Preview(showBackground = true)
@Composable
private fun ListingScreenErrorPreview() {
    ListingScreenPreview(
        state = ListingState(fetchState = FetchState.Failed(DomainError.NETWORK)),
    )
}

@Preview(showBackground = true)
@Composable
private fun ListingScreenEmptyPreview() {
    ListingScreenPreview(state = ListingState(hasLoadedOnce = true))
}

@Preview(showBackground = true)
@Composable
private fun ListingScreenOfflinePreview() {
    ListingScreenPreview(
        state = ListingState(
            universities = previewUniversities,
            isStale = true,
            hasLoadedOnce = true,
        ),
    )
}

// endregion
