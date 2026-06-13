package com.semyon.universityapp.feature.details

import android.os.Bundle
import android.transition.Slide
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.details.databinding.FragmentDetailsBinding
import com.semyon.universityapp.feature.details.mapper.toParcel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DetailsFragment : Fragment() {

    companion object {
        const val RESULT_KEY = "details_result"
        const val KEY_SHOULD_REFRESH = "should_refresh"

        fun createArguments(university: University): Bundle =
            bundleOf(DetailsViewModel.EXTRA_UNIVERSITY to university.toParcel())
    }

    private var _binding: FragmentDetailsBinding? = null
    private val binding get() = checkNotNull(_binding) { "Binding accessed outside the view lifecycle" }

    private val viewModel: DetailsViewModel by viewModels()

    // Refresh result is delivered from onDestroyView (after the pop animation), not at click time:
    private var pendingRefreshResult = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        //add animations for page.
        enterTransition = Slide(Gravity.END).apply { duration = 250 }
        returnTransition = Slide(Gravity.END).apply { duration = 250 }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDetailsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyWindowInsets()
        setupListeners()
        collectState()
        collectEffects()
    }

    override fun onDestroyView() {
        if (pendingRefreshResult) {
            pendingRefreshResult = false
            setFragmentResult(RESULT_KEY, bundleOf(KEY_SHOULD_REFRESH to true))
        }
        _binding = null
        super.onDestroyView()
    }

    // Edge-to-edge activity: this View screen handles its own insets - app bar below the status
    // bar/cutout, scroll content reachable above the nav bar.
    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.appBarLayout.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            binding.scrollView.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    private fun setupListeners() {
        binding.toolbar.setNavigationOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        binding.buttonRefresh.setOnClickListener {
            viewModel.handleIntent(DetailsIntent.Refresh)
        }
    }

    private fun collectState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state -> renderState(state) }
            }
        }
    }

    private fun collectEffects() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.effect.collect { effect ->
                    when (effect) {
                        DetailsEffect.RefreshAndGoBack -> finishWithRefresh()
                    }
                }
            }
        }
    }

    private fun renderState(state: DetailsState) {
        val u = state.university
        binding.toolbar.title = u.name
        with(binding) {
            textName.text = u.name
            textCountry.text = u.country
            textAlphaTwoCode.text = u.alphaTwoCode
            val hasStateProvince = u.stateProvince != null
            labelStateProvince.isVisible = hasStateProvince
            textStateProvince.isVisible = hasStateProvince
            textStateProvince.text = u.stateProvince.orEmpty()
            textDomains.text = u.domains.joinToString("\n").ifBlank { "-" }
            textWebPages.text = u.webPages.joinToString("\n").ifBlank { "-" }
        }
    }

    private fun finishWithRefresh() {
        pendingRefreshResult = true
        // Pop via the dispatcher, not parentFragmentManager: the host's NavController owns the
        // back stack and hooks the dispatcher - this fragment deliberately doesn't know that.
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}
