package com.yugentech.quill.navigation.host

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.yugentech.quill.R
import com.yugentech.quill.navigation.navgraph.aboutGraph
import com.yugentech.quill.navigation.navgraph.accountGraph
import com.yugentech.quill.navigation.navgraph.bookFeatureGraph
import com.yugentech.quill.navigation.navgraph.mainGraph
import com.yugentech.quill.navigation.navgraph.settingsGraph
import com.yugentech.quill.navigation.navgraph.sourceGraph
import com.yugentech.quill.navigation.screen.AppScreen
import com.yugentech.quill.theme.viewmodel.ThemeViewModel
import com.yugentech.quill.ui.access.common.components.AuraBackgroundState
import com.yugentech.quill.ui.access.common.components.AuraRoutes
import com.yugentech.quill.ui.access.common.components.AuraTheme
import com.yugentech.quill.ui.access.common.components.LocalAuraBackground
import com.yugentech.quill.ui.access.common.components.QuillAuraBackground
import com.yugentech.quill.ui.access.onboarding.parent.OnboardingScreen

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AppNavHost(
    navController: NavHostController,
    themeViewModel: ThemeViewModel,
    showOnboarding: Boolean,
    onOnboardingComplete: () -> Unit,
    shouldNavigateToHome: Boolean = false,
    onNavigatedToHome: () -> Unit = {}
) {
    val context = LocalContext.current

    val startDestination = remember {
        if (showOnboarding) AppScreen.Onboarding.route else AppScreen.Main.route
    }

    var onboardingFinished by rememberSaveable { mutableStateOf(false) }
    val onboardingPending = showOnboarding && !onboardingFinished

    LaunchedEffect(showOnboarding) {
        if (!showOnboarding) onboardingFinished = false
    }

    LaunchedEffect(onboardingPending) {
        val currentRoute = navController.currentDestination?.route
        if (onboardingPending) {
            if (currentRoute != AppScreen.Onboarding.route) {
                navController.navigate(AppScreen.Onboarding.route) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        } else {
            if (currentRoute == AppScreen.Onboarding.route) {
                navController.navigate(AppScreen.Main.route) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(shouldNavigateToHome) {
        if (shouldNavigateToHome) {
            navController.popBackStack(AppScreen.Main.route, inclusive = false)
            onNavigatedToHome()
        }
    }

    val currentEntry by navController.currentBackStackEntryAsState()
    val onAura = currentEntry?.destination?.route in AuraRoutes
    val auraBackground = remember { AuraBackgroundState() }
    val transitions = rememberNavTransitions()

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = onAura,
            enter = fadeIn(animationSpec = tween(300)),
            exit = fadeOut(animationSpec = tween(300))
        ) {
            AuraTheme {
                QuillAuraBackground(modifier = Modifier.fillMaxSize())
            }
        }

        CompositionLocalProvider(LocalAuraBackground provides auraBackground) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                enterTransition = { transitions.enter(this) },
                exitTransition = { transitions.exit(this) },
                popEnterTransition = { transitions.popEnter(this) },
                popExitTransition = { transitions.popExit(this) }
            ) {
                composable(AppScreen.Onboarding.route) {
                    OnboardingScreen(
                        onFinish = {
                            if (!onboardingFinished) {
                                onboardingFinished = true
                                onOnboardingComplete()
                            }
                        }
                    )
                }

                composable(AppScreen.OnboardingReplay.route) {
                    OnboardingScreen(
                        onFinish = { navController.popBackStack() },
                        finishLabel = stringResource(R.string.onboarding_done)
                    )
                }

                mainGraph(
                    navController = navController,
                    context = context
                )
                sourceGraph(
                    navController = navController
                )
                bookFeatureGraph(navController, context)
                accountGraph(navController)
                settingsGraph(navController, themeViewModel)
                aboutGraph(navController)
            }
        }
    }
}