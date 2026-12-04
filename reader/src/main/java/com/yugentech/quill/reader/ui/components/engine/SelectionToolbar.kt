package com.yugentech.quill.reader.ui.components.engine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yugentech.quill.domain.dictionary.DictionaryEntry
import com.yugentech.quill.reader.R
import com.yugentech.quill.reader.dictionary.DictionaryHtmlParser
import com.yugentech.quill.reader.dictionary.EnglishWordNormalizer
import com.yugentech.quill.reader.dictionary.WordLookupState
import com.yugentech.theme.LocalBlurEnabled
import com.yugentech.theme.tokens.corners
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

@Composable
fun SelectionToolbar(
    selectionInfo: SelectionInfo,
    wordLookupState: WordLookupState,
    hazeState: HazeState,
    readerBgIsLight: Boolean = false,
    onHighlight: () -> Unit,
    onExpandDefinition: (DictionaryEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val blurEnabled = LocalBlurEnabled.current
    val isSingleWord = remember(selectionInfo.text) {
        EnglishWordNormalizer.isSingleWord(selectionInfo.text)
    }

    // On light ebook backgrounds the frosted glass blurs to near-white and disappears.
    // Use a more opaque, slightly darker surface so the toolbar stays readable on any theme.
    val hazeBackgroundColor = if (readerBgIsLight) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
    }
    val solidBackgroundColor = if (readerBgIsLight) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val shape = RoundedCornerShape(MaterialTheme.corners.large)

    Surface(
        shape = shape,
        color = if (blurEnabled) Color.Transparent else solidBackgroundColor,
        modifier = modifier
            .padding(horizontal = 24.dp)
            .then(
                if (isSingleWord) {
                    Modifier.widthIn(min = 220.dp, max = 340.dp)
                } else {
                    Modifier.widthIn(min = 112.dp, max = 180.dp)
                }
            )
            .clip(shape)
            .then(
                if (blurEnabled) {
                    Modifier.hazeEffect(
                        state = hazeState,
                        style = HazeDefaults.style(
                            backgroundColor = hazeBackgroundColor,
                            blurRadius = 14.dp,
                            noiseFactor = 0.05f
                        )
                    )
                } else {
                    Modifier
                }
            )
    ) {
        if (isSingleWord) {
            WordMeaningCard(
                rawWord = selectionInfo.text,
                lookupState = wordLookupState,
                onHighlight = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onHighlight()
                },
                onExpandDefinition = { entry ->
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onExpandDefinition(entry)
                }
            )
        } else {
            HighlightOnlyPill(
                onHighlight = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onHighlight()
                }
            )
        }
    }
}

@Composable
private fun WordMeaningCard(
    rawWord: String,
    lookupState: WordLookupState,
    onHighlight: () -> Unit,
    onExpandDefinition: (DictionaryEntry) -> Unit
) {
    val cleanedWord = remember(rawWord) { EnglishWordNormalizer.cleanToken(rawWord) }
    val foundEntry = (lookupState as? WordLookupState.Found)?.entry

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (foundEntry != null) {
                    Modifier.clickable(role = Role.Button) {
                        onExpandDefinition(foundEntry)
                    }
                } else {
                    Modifier
                }
            )
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = foundEntry?.headword ?: cleanedWord.ifEmpty { rawWord.trim() },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (foundEntry != null &&
                    !foundEntry.queriedWord.equals(foundEntry.headword, ignoreCase = true)
                ) {
                    Text(
                        text = stringResource(R.string.reader_dictionary_from_form, foundEntry.queriedWord),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onHighlight,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Brush,
                        contentDescription = stringResource(R.string.reader_highlight),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (foundEntry != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.reader_dictionary_full_definition),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        when (lookupState) {
            is WordLookupState.Idle,
            is WordLookupState.Loading -> {
                Text(
                    text = stringResource(R.string.reader_dictionary_looking_up),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            is WordLookupState.Found -> {
                val preview = remember(lookupState.entry) {
                    DictionaryHtmlParser.extractPreview(lookupState.entry)
                }
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            is WordLookupState.NotFound -> {
                Text(
                    text = stringResource(R.string.reader_dictionary_not_found),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

private val IconSlotSize = 32.dp

@Composable
private fun HighlightOnlyPill(
    onHighlight: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(MaterialTheme.corners.medium))
            .clickable(onClick = onHighlight, role = Role.Button)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(IconSlotSize)
        ) {
            Icon(
                imageVector = Icons.Rounded.Brush,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.reader_highlight),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp
            ),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.95f),
            maxLines = 1
        )
    }
}
