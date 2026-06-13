package com.semyon.universityapp.feature.details

import com.semyon.universityapp.core.domain.model.University

sealed interface DetailsIntent {
    data object Refresh : DetailsIntent
}

data class DetailsState(
    val university: University,
)

sealed interface DetailsEffect {
    data object RefreshAndGoBack : DetailsEffect
}
