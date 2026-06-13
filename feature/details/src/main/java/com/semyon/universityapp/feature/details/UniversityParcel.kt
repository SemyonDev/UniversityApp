package com.semyon.universityapp.feature.details

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * Parcelable transport for [University], keeping the pure domain model free of Intents.
 * Needs Kotlin 2.2.20+ - earlier parcelize silently generates nothing under AGP 9 (KT-74420).
 */
@Parcelize
internal data class UniversityParcel(
    val id: Long,
    val name: String,
    val country: String,
    val alphaTwoCode: String,
    val stateProvince: String?,
    val domains: List<String>,
    val webPages: List<String>,
) : Parcelable
