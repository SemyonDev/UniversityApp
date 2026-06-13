package com.semyon.universityapp.feature.listing

import androidx.annotation.StringRes
import com.semyon.universityapp.core.domain.common.DomainError

@StringRes
fun DomainError.toMessageRes(): Int = when (this) {
    DomainError.NETWORK -> R.string.error_network
    DomainError.SERVER -> R.string.error_server
    DomainError.UNKNOWN -> R.string.error_unknown
}
