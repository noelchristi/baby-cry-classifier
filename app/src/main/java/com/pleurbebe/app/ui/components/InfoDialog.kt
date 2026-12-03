package com.pleurbebe.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pleurbebe.app.R

@Composable
fun InfoDialog(
    onDismiss: () -> Unit,
    onShowTerms: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null
            )
        },
        title = { Text(stringResource(R.string.privacy_dialog_title)) },
        text = { Text(stringResource(R.string.privacy_dialog_text)) },
        dismissButton = {
            TextButton(onClick = onShowTerms) {
                Text(stringResource(R.string.terms_view))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
