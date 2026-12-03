package com.yugentech.quill.navigation.navgraph

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.yugentech.quill.insights.viewmodel.InsightsViewModel
import com.yugentech.quill.navigation.screen.AppScreen
import com.yugentech.quill.ui.info.insights.parent.InsightsScreen
import org.koin.androidx.compose.koinViewModel

fun NavGraphBuilder.accountGraph(
    navController: NavHostController
) {
    composable(AppScreen.Insights.route) {
        val viewModel: InsightsViewModel = koinViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        InsightsScreen(
            uiState = uiState,
            onBack = { navController.popBackStack() },
            showAira = true
        )
    }
}
