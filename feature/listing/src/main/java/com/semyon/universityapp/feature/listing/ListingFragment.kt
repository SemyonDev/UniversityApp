package com.semyon.universityapp.feature.listing

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.details.DetailsFragment
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ListingFragment : Fragment() {

    private val viewModel: ListingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        parentFragmentManager.setFragmentResultListener(
            DetailsFragment.RESULT_KEY,
            this,
        ) { _, result ->
            if (result.getBoolean(DetailsFragment.KEY_SHOULD_REFRESH)) {
                viewModel.handleIntent(ListingIntent.RefreshUniversities)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        // Dispose with the view lifecycle: Navigation destroys the view while Details is on top
        // but keeps the fragment (and ViewModel state) on the back stack; both rebuild on return.
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

        setContent {
            ListingRoute(
                viewModel = viewModel,
                onNavigateToDetails = ::navigateToDetails,
            )
        }
    }

    private fun navigateToDetails(university: University) {
        val navController = findNavController()
        // Double-tap guard: only navigate while still on the source destination. The second tap
        // arrives after the first moved us off it, and is dropped. Self-resetting on pop.
        if (navController.currentDestination?.id != R.id.listingFragment) return

        navController.navigate(
            R.id.action_listing_to_details,
            DetailsFragment.createArguments(university),
        )
    }
}
