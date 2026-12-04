package com.yugentech.quill.reader.ui.parent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.yugentech.quill.reader.ui.components.overlay.ReaderOverlayState
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import kotlin.math.abs
import com.yugentech.quill.reader.localization.ReaderStrings
import com.yugentech.quill.reader.R

@Stable
class ReaderScreenState(
    private val publication: Publication,
    allPositions: List<Locator>,
    private val totalPages: Int,
    initialLocator: Locator?
) {
    var allPositions by mutableStateOf(allPositions)
    var isMenuVisible by mutableStateOf(false)
    var showSettingsSheet by mutableStateOf(false)
    var showTocSheet by mutableStateOf(false)
    var showSoundSheet by mutableStateOf(false)
    var isBrightnessInteracting by mutableStateOf(false)
    var targetJumpHref by mutableStateOf<String?>(null)
    var pendingSeekProgress by mutableStateOf<Double?>(null)
    var currentLocator by mutableStateOf(initialLocator)
    var isScrubbing by mutableStateOf(false)
    private val chapterProgressMap = mutableMapOf<String, Locator>()
    private var previousHref by mutableStateOf<String?>(null)
    var isHandlingAutoJump by mutableStateOf(false)
    var isExplicitJump by mutableStateOf(false)
    var targetLocator by mutableStateOf<Locator?>(null)

    private val displayTitle: String
        get() = currentLocator?.title ?: publication.metadata.title ?: ReaderStrings.get(R.string.reader_chapter)

    private val chapterPagesLeft: Int
        get() {
            val href = currentLocator?.href ?: return 0
            val chapterPositions = allPositions.filter { it.href == href }
            val currentProgression = currentLocator?.locations?.progression ?: 0.0
            val currentIndex = chapterPositions
                .indexOfLast { (it.locations.progression ?: 0.0) <= currentProgression }
                .coerceAtLeast(0)
            return (chapterPositions.size - 1 - currentIndex).coerceAtLeast(0)
        }

    val overlayState: ReaderOverlayState
        get() = ReaderOverlayState(
            bookTitle = publication.metadata.title ?: ReaderStrings.get(R.string.reader_book),
            chapterTitle = displayTitle,
            chapterPagesLeft = chapterPagesLeft,
            progress = (currentLocator?.locations?.totalProgression ?: 0.0).toFloat(),
            totalPages = totalPages
        )

    fun toggleMenu() {
        isMenuVisible = !isMenuVisible
    }

    fun handleLocatorChange(newLocator: Locator) {
        currentLocator = newLocator
        val currentHref = newLocator.href.toString()

        if (isHandlingAutoJump) {
            isHandlingAutoJump = false
            previousHref = currentHref
            chapterProgressMap[currentHref] = newLocator
            return
        }

        if (isExplicitJump) {
            isExplicitJump = false
            previousHref = currentHref
            chapterProgressMap[currentHref] = newLocator
            return
        }

        if (previousHref != null && previousHref != currentHref) {
            val savedLocator = chapterProgressMap[currentHref]
            if (savedLocator != null) {
                val currentProg = newLocator.locations.progression ?: 0.0
                val savedProg = savedLocator.locations.progression ?: 0.0

                if (abs(currentProg - savedProg) > 0.01) {
                    isHandlingAutoJump = true
                    targetLocator = savedLocator
                    return
                }
            }
        }

        previousHref = currentHref
        chapterProgressMap[currentHref] = newLocator
    }
}

@Composable
fun rememberReaderScreenState(
    publication: Publication,
    allPositions: List<Locator>,
    totalPages: Int,
    initialLocator: Locator?
): ReaderScreenState {
    val state = remember(publication, totalPages) {
        ReaderScreenState(publication, allPositions, totalPages, initialLocator)
    }
    SideEffect {
        state.allPositions = allPositions
    }
    return state
}