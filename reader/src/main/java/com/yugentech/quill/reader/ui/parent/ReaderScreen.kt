package com.yugentech.quill.reader.ui.parent

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.yugentech.quill.reader.localization.ReaderStrings
import com.yugentech.theme.rememberSmoothBottomScrimBrush
import com.yugentech.theme.rememberSmoothScrimBrush
import com.yugentech.theme.tokens.corners
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import com.yugentech.quill.reader.sound.model.BackgroundSound
import com.yugentech.quill.reader.ui.components.dictionarySheet.DictionarySheet
import com.yugentech.quill.reader.ui.components.highlightSheet.HighlightSheet
import com.yugentech.quill.reader.settings.model.ReaderSettings
import com.yugentech.quill.reader.ui.components.engine.ReaderDefaults
import com.yugentech.quill.reader.ui.components.engine.ReadiumEngine
import com.yugentech.quill.reader.ui.components.overlay.ReaderAction
import com.yugentech.quill.reader.ui.components.overlay.ReaderMenuOverlay
import com.yugentech.quill.reader.ui.components.settingsSheet.SettingsSheet
import com.yugentech.quill.reader.ui.components.soundSheet.SoundSelectionSheet
import com.yugentech.quill.reader.ui.components.tocSheet.TocSheet
import com.yugentech.quill.reader.viewmodel.reader.ReaderUiState
import com.yugentech.quill.reader.viewmodel.reader.ReaderViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import com.yugentech.quill.reader.R
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalReadiumApi::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    uiState: ReaderUiState,
    onBackClick: () -> Unit,
    preferences: ReaderSettings,
    statusBarHeight: Dp = 0.dp,
    onPreferencesChange: (EpubPreferences) -> Unit,
    onLocatorChange: (Locator) -> Unit,
    onMenuVisibilityChange: (Boolean) -> Unit = {}
) {
    when (uiState) {
        is ReaderUiState.Idle -> Unit
        is ReaderUiState.Error -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = stringResource(R.string.reader_error, uiState.message), color = Color.Red)
            }
        }

        is ReaderUiState.Success -> ReaderSuccess(
            viewModel = viewModel,
            state = uiState,
            onBackClick = onBackClick,
            preferences = preferences,
            statusBarHeight = statusBarHeight,
            onPreferencesChange = onPreferencesChange,
            onLocatorChange = onLocatorChange,
            onMenuVisibilityChange = onMenuVisibilityChange
        )
    }
}

@OptIn(ExperimentalReadiumApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSuccess(
    viewModel: ReaderViewModel,
    state: ReaderUiState.Success,
    onBackClick: () -> Unit,
    preferences: ReaderSettings,
    statusBarHeight: Dp,
    onPreferencesChange: (EpubPreferences) -> Unit,
    onLocatorChange: (Locator) -> Unit,
    onMenuVisibilityChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val allPositions by viewModel.positions.collectAsState()
    val screenState = rememberReaderScreenState(
        publication = state.publication,
        allPositions = allPositions,
        totalPages = state.totalPages,
        initialLocator = state.initialLocator
    )

    val activeDecorations by viewModel.decorations.collectAsState()
    val ignorePublisherPaddingBooks by viewModel.ignorePublisherPaddingBooks.collectAsState()
    val ignorePublisherPadding = state.bookId in ignorePublisherPaddingBooks
    val bookImageSizePercent by viewModel.bookImageSizePercent.collectAsState()
    val bookOrnamentSizePercent by viewModel.bookOrnamentSizePercent.collectAsState()
    val wordLookupState by viewModel.wordLookupState.collectAsState()

    var pendingHighlightLocator by remember { mutableStateOf<Locator?>(null) }
    val sheetState = rememberModalBottomSheetState()
    var activeDictionaryEntry by remember { mutableStateOf<Pair<DictionaryEntry, Locator?>?>(null) }
    val dictionarySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var highlightToDelete by remember { mutableStateOf<Decoration?>(null) }

    var lastToastedHref by remember { mutableStateOf(state.initialLocator?.href?.toString()) }
    var chapterToastTitle by remember { mutableStateOf<String?>(null) }

    val tocTitleByHref = remember(state.publication) {
        buildMap {
            fun collect(links: List<Link>) {
                for (link in links) {
                    val key = link.href.toString().substringBefore("#")
                    val title = link.title?.trim()
                    if (!title.isNullOrEmpty() && !containsKey(key)) {
                        put(key, title)
                    }
                    if (link.children.isNotEmpty()) collect(link.children)
                }
            }
            collect(state.publication.tableOfContents)
        }
    }

    LaunchedEffect(screenState.currentLocator) {
        val locator = screenState.currentLocator ?: return@LaunchedEffect
        val newHref = locator.href.toString()
        if (lastToastedHref == null) {
            lastToastedHref = newHref
            return@LaunchedEffect
        }
        if (newHref != lastToastedHref) {
            lastToastedHref = newHref
            val cleanHref = newHref.substringBefore("#")
            val title = tocTitleByHref[cleanHref]
                ?: locator.title?.takeIf { it.isNotBlank() }
                ?: state.publication.readingOrder
                    .indexOfFirst { it.href.toString().substringBefore("#") == cleanHref }
                    .takeIf { it >= 0 }
                    ?.let { "${ReaderStrings.get(R.string.reader_chapter)} ${it + 1}" }
                ?: ReaderStrings.get(R.string.reader_chapter)
            chapterToastTitle = title
        }
    }

    LaunchedEffect(chapterToastTitle) {
        if (chapterToastTitle != null) {
            delay(2200L)
            chapterToastTitle = null
        }
    }

    LaunchedEffect(screenState.isMenuVisible) {
        onMenuVisibilityChange(screenState.isMenuVisible)
    }

    LaunchedEffect(
        screenState.isMenuVisible,
        screenState.isBrightnessInteracting,
        screenState.isScrubbing
    ) {
        if (screenState.isMenuVisible && !screenState.isBrightnessInteracting && !screenState.isScrubbing) {
            delay(4000L)
            screenState.isMenuVisible = false
        }
    }

    val isPagedMode = preferences.epub.scroll == false

    // Mode transition orchestration
    var engineScrollMode by remember { mutableStateOf(preferences.epub.scroll ?: true) }
    var isTransitioningMode by remember { mutableStateOf(true) }
    var hasInitialLocator by remember(engineScrollMode) { mutableStateOf(false) }

    LaunchedEffect(preferences.epub.scroll) {
        val newScroll = preferences.epub.scroll ?: true
        if (newScroll != engineScrollMode) {
            isTransitioningMode = true
            delay(250) // Wait for fade out
            engineScrollMode = newScroll
            val maxWait = if (newScroll) 800L else 500L
            withTimeoutOrNull(maxWait) {
                snapshotFlow { hasInitialLocator }.first { it }
            }
            delay(120)
            isTransitioningMode = false
        } else {
            val maxWait = if (newScroll) 750L else 450L
            withTimeoutOrNull(maxWait) {
                snapshotFlow { hasInitialLocator }.first { it }
            }
            delay(80)
            isTransitioningMode = false
        }
    }

    val readerAlpha by animateFloatAsState(
        targetValue = if (isTransitioningMode) 0f else 1f,
        animationSpec = tween(300),
        label = "ReaderAlpha"
    )

    val targetBgColor = Color(
        preferences.epub.backgroundColor?.int
            ?: ReaderDefaults.getPreferences().backgroundColor!!.int
    )
    val animatedBgColor by animateColorAsState(
        targetValue = targetBgColor,
        animationSpec = if (isPagedMode) snap() else tween(300),
        label = "ReaderBg"
    )

    // acknowledgedBgColor is updated after a delay; while it differs from targetBgColor the
    // overlay is active. Because the comparison is done IN composition (not in a LaunchedEffect)
    // the overlay becomes visible in the SAME frame where the colour changes — eliminating
    // the 1-frame two-piece flash that a LaunchedEffect-driven approach would still produce.
    var acknowledgedBgColor by remember { mutableStateOf(targetBgColor) }
    val themeOverlayOn = acknowledgedBgColor != targetBgColor
    LaunchedEffect(targetBgColor) {
        delay(120)
        acknowledgedBgColor = targetBgColor
    }
    val overlayAlpha by animateFloatAsState(
        targetValue = if (themeOverlayOn) 1f else 0f,
        animationSpec = if (themeOverlayOn) snap() else tween(180),
        label = "ThemeOverlay"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(animatedBgColor)
    ) {
        // Use a fixed padding in Paged mode to avoid shifting when system bars are toggled
        val engineModifier = if (engineScrollMode == false) Modifier.padding(top = statusBarHeight) else Modifier

        Box(modifier = Modifier.fillMaxSize().alpha(readerAlpha)) {
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            ReadiumEngine(
                modifier = engineModifier,
                publication = state.publication,
                bookId = state.bookId,
                initialLocation = screenState.currentLocator ?: state.initialLocator,
                targetJumpHref = screenState.targetJumpHref,
                targetSeekProgress = screenState.pendingSeekProgress,
                targetLocator = screenState.targetLocator,
                allPositions = allPositions,
                preferences = preferences.epub.copy(scroll = engineScrollMode),
                imageTone = preferences.imageTone,
                imageSizePercent = bookImageSizePercent,
                ornamentSizePercent = bookOrnamentSizePercent,
                imageBorderRadiusDp = preferences.imageBorderRadiusDp,
                ignorePublisherPadding = ignorePublisherPadding,
                commands = viewModel.commands,
                wordLookupState = wordLookupState,
                decorations = activeDecorations,
                onTap = { screenState.toggleMenu() },
                onSelectionAction = { locator ->
                    pendingHighlightLocator = locator
                },
                onWordSelected = { word ->
                    viewModel.lookupWord(word)
                },
                onClearWordLookup = {
                    viewModel.clearWordLookup()
                },
                onExpandDefinition = { entry, locator ->
                    activeDictionaryEntry = entry to locator
                },
                onDecorationTapped = { tappedDecoration ->
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    highlightToDelete = tappedDecoration
                },
                onJumpComplete = { screenState.targetJumpHref = null },
                onSeekComplete = { screenState.pendingSeekProgress = null },
                onTargetLocatorComplete = { screenState.targetLocator = null },
                onLocatorChange = { newLocator ->
                    hasInitialLocator = true
                    screenState.handleLocatorChange(newLocator)
                    onLocatorChange(newLocator)
                }
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(72.dp)
                    .background(
                        rememberSmoothScrimBrush(
                            color = animatedBgColor,
                            topAlpha = 1f,
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navBarBottom + 36.dp)
                    .background(
                        rememberSmoothBottomScrimBrush(
                            color = animatedBgColor,
                            bottomAlpha = 1f
                        )
                    )
            )
        }

        // Night light overlay
        if (preferences.nightLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFE58F00).copy(alpha = 0.15f))
                    .zIndex(0.5f)
            )
        }

        AnimatedVisibility(
            visible = chapterToastTitle != null && !screenState.isMenuVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusBarHeight + 12.dp, start = 24.dp, end = 24.dp)
                .zIndex(2f)
        ) {
            Surface(
                shape = RoundedCornerShape(MaterialTheme.corners.pill),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                shadowElevation = 4.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            ) {
                Text(
                    text = chapterToastTitle.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        ReaderMenuOverlay(
            modifier = Modifier.zIndex(1f),
            isVisible = screenState.isMenuVisible,
            readerOverlayState = screenState.overlayState,
            currentSound = viewModel.activeSound.collectAsState().value,
            lastSelectedSound = preferences.lastSelectedSound,
            soundEnabled = preferences.soundEnabled,
            onAction = { action ->
                when (action) {
                    is ReaderAction.OnBackClick -> onBackClick()
                    is ReaderAction.OnSettingsClick -> {
                        screenState.isMenuVisible = false
                        screenState.showSettingsSheet = true
                    }

                    is ReaderAction.OnTocClick -> {
                        screenState.isMenuVisible = false
                        screenState.showTocSheet = true
                    }

                    is ReaderAction.OnSoundClick -> {
                        screenState.isMenuVisible = false
                        screenState.showSoundSheet = true
                    }

                    is ReaderAction.OnSeek -> {
                        screenState.isExplicitJump = true
                        screenState.pendingSeekProgress = action.progress.toDouble()
                    }

                    is ReaderAction.OnScrubStart -> screenState.isScrubbing = true
                    is ReaderAction.OnScrubEnd -> screenState.isScrubbing = false
                    is ReaderAction.OnBrightnessInteraction -> screenState.isBrightnessInteracting =
                        action.isInteracting

                    is ReaderAction.OnSoundQuickToggle -> {
                        viewModel.quickToggleSound()
                    }
                }
            }
        )

        // Theme-change overlay: drawn on top of everything (zIndex 2) so it covers both
        // the status-bar strip (Compose) and the WebView area during the rendering gap.
        if (overlayAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(targetBgColor.copy(alpha = overlayAlpha))
                    .zIndex(2f)
            )
        }
    }

    if (pendingHighlightLocator != null) {
        HighlightSheet(
            sheetState = sheetState,
            onDismiss = { pendingHighlightLocator = null },
            onSave = { colorInt ->
                val locator = pendingHighlightLocator!!

                viewModel.addHighlight(
                    bookId = state.bookId,
                    locatorJson = locator.toJSON().toString(),
                    colorInt = colorInt
                )

                pendingHighlightLocator = null
            }
        )
    }

    activeDictionaryEntry?.let { (entry, wordLocator) ->
        DictionarySheet(
            entry = entry,
            sheetState = dictionarySheetState,
            onDismiss = { activeDictionaryEntry = null },
            onHighlightWord = wordLocator?.let { loc ->
                {
                    activeDictionaryEntry = null
                    pendingHighlightLocator = loc
                }
            }
        )
    }

    if (highlightToDelete != null) {
        AlertDialog(
            onDismissRequest = { highlightToDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.reader_delete_highlight),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.reader_delete_highlight_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        viewModel.deleteHighlight(highlightToDelete!!.id)
                        highlightToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.reader_delete))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        highlightToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.reader_cancel))
                }
            }
        )
    }

    if (screenState.showTocSheet) {
        TocSheet(
            publication = state.publication,
            allPositions = allPositions,
            currentHref = screenState.currentLocator?.href?.toString(),
            onDismiss = { screenState.showTocSheet = false },
            onTocItemClick = { href ->
                screenState.isExplicitJump = true
                screenState.targetJumpHref = href
                screenState.showTocSheet = false
            }
        )
    }

    if (screenState.showSoundSheet) {
        val activeSound by viewModel.activeSound.collectAsState()
        val selectedSound = if (activeSound != BackgroundSound.NONE) activeSound else preferences.lastSelectedSound

        SoundSelectionSheet(
            selectedSound = selectedSound,
            isSoundOn = preferences.soundEnabled,
            autoPlayEnabled = preferences.autoPlaySound,
            onSoundEnabledChange = { viewModel.setSoundEnabled(it) },
            onSoundToggle = { viewModel.previewSound(it) },
            onAutoPlayChange = { viewModel.updateAutoPlaySound(it) },
            onDismiss = {
                viewModel.stopPreview()
                screenState.showSoundSheet = false
            }
        )
    }

    if (screenState.showSettingsSheet) {
        SettingsSheet(
            preferences = preferences,
            onPreferencesChange = {
                onPreferencesChange(it.copy(publisherStyles = false))
            },
            onVolumeNavigationChange = { viewModel.updateVolumeNavigation(it) },
            onNightLightChange = { viewModel.updateNightLight(it) },
            onImageToneChange = { viewModel.updateImageTone(it) },
            imageSizePercent = bookImageSizePercent,
            ornamentSizePercent = bookOrnamentSizePercent,
            onImageSizePercentChange = { viewModel.updateBookImageSizePercent(state.bookId, it) },
            onOrnamentSizePercentChange = { viewModel.updateBookOrnamentSizePercent(state.bookId, it) },
            onImageBorderRadiusChange = { viewModel.updateImageBorderRadiusDp(it) },
            ignorePublisherPadding = ignorePublisherPadding,
            onIgnorePublisherPaddingChange = { viewModel.updateIgnorePublisherPadding(state.bookId, it) },
            onDismiss = { screenState.showSettingsSheet = false }
        )
    }
}
