package com.yugentech.quill.ui.tabs.settingsScreen.components.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yugentech.quill.R
import com.yugentech.quill.ui.common.components.QuillDialog

/** How a local library export or import went. Only an OK button: there's nothing to choose. */
@Composable
fun BackupResultDialog(
    success: Boolean,
    title: String,
    message: String,
    onDismiss: () -> Unit
) {
    QuillDialog(
        icon = if (success) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
        title = title,
        message = message,
        primaryLabel = stringResource(R.string.ok),
        onPrimary = onDismiss,
        onDismiss = onDismiss,
        destructive = !success
    )
}
