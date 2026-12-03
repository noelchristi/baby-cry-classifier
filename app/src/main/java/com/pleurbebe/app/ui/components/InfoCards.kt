package com.pleurbebe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pleurbebe.app.R
import com.pleurbebe.app.model.BabyCryUiState
import com.pleurbebe.app.model.ListeningError
import com.pleurbebe.app.model.PermissionState

@Composable
fun DisclaimerCard() {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.disclaimer_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.disclaimer_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PermissionCard(
    uiState: BabyCryUiState,
    onRequestMicrophone: () -> Unit,
    onOpenSettings: () -> Unit
) {
    when (uiState.permissionState) {
        PermissionState.DENIED -> InfoActionCard(
            icon = Icons.Filled.Mic,
            title = stringResource(R.string.permission_title),
            text = stringResource(R.string.permission_rationale),
            actionLabel = stringResource(R.string.permission_allow),
            onAction = onRequestMicrophone
        )

        PermissionState.PERMANENTLY_DENIED -> InfoActionCard(
            icon = Icons.Filled.Settings,
            title = stringResource(R.string.permission_permanently_denied_title),
            text = stringResource(R.string.permission_permanently_denied_text),
            actionLabel = stringResource(R.string.open_settings),
            onAction = onOpenSettings
        )

        else -> Unit
    }
}

@Composable
fun NotificationWarningCard(
    uiState: BabyCryUiState,
    onRequestNotification: () -> Unit
) {
    if (!uiState.notificationPermissionWarning) return

    InfoActionCard(
        icon = Icons.Filled.NotificationsOff,
        title = stringResource(R.string.notification_warning_title),
        text = stringResource(R.string.notification_warning_text),
        actionLabel = stringResource(R.string.notification_allow),
        onAction = onRequestNotification
    )
}

@Composable
fun ErrorCard(
    uiState: BabyCryUiState,
    onRetry: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearError: () -> Unit
) {
    val error = uiState.error ?: return
    val permanentlyDenied = uiState.permissionState == PermissionState.PERMANENTLY_DENIED

    val title = when (error) {
        ListeningError.MODEL_MISSING -> stringResource(R.string.error_model_missing_title)
        ListeningError.MODEL_LOAD_FAILED -> stringResource(R.string.error_model_load_title)
        ListeningError.MICROPHONE_PERMISSION_DENIED -> stringResource(R.string.error_permission_title)
        ListeningError.MICROPHONE_BUSY -> stringResource(R.string.error_mic_busy_title)
        ListeningError.AUDIO_READ_FAILED -> stringResource(R.string.error_audio_read_title)
        ListeningError.INFERENCE_FAILED -> stringResource(R.string.error_inference_title)
        ListeningError.UNKNOWN -> stringResource(R.string.error_unknown_title)
    }
    val message = when (error) {
        ListeningError.MODEL_MISSING -> stringResource(R.string.error_model_missing_text)
        ListeningError.MODEL_LOAD_FAILED -> stringResource(R.string.error_model_load_text)
        ListeningError.MICROPHONE_PERMISSION_DENIED -> stringResource(R.string.error_permission_text)
        ListeningError.MICROPHONE_BUSY -> stringResource(R.string.error_mic_busy_text)
        ListeningError.AUDIO_READ_FAILED -> stringResource(R.string.error_audio_read_text)
        ListeningError.INFERENCE_FAILED -> stringResource(R.string.error_inference_text)
        ListeningError.UNKNOWN -> stringResource(R.string.error_unknown_text)
    }

    val actionLabel: String? = when (error) {
        ListeningError.MODEL_MISSING -> null
        ListeningError.MODEL_LOAD_FAILED,
        ListeningError.MICROPHONE_BUSY,
        ListeningError.AUDIO_READ_FAILED,
        ListeningError.INFERENCE_FAILED,
        ListeningError.UNKNOWN -> stringResource(R.string.retry)

        ListeningError.MICROPHONE_PERMISSION_DENIED -> if (permanentlyDenied) {
            stringResource(R.string.open_settings)
        } else {
            stringResource(R.string.permission_allow)
        }
    }
    val action: (() -> Unit)? = when (error) {
        ListeningError.MODEL_MISSING -> null
        ListeningError.MODEL_LOAD_FAILED,
        ListeningError.MICROPHONE_BUSY,
        ListeningError.AUDIO_READ_FAILED,
        ListeningError.INFERENCE_FAILED,
        ListeningError.UNKNOWN -> onRetry

        ListeningError.MICROPHONE_PERMISSION_DENIED -> if (permanentlyDenied) {
            onOpenSettings
        } else {
            onRequestMicrophone
        }
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null && actionLabel != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = action) {
                    Text(actionLabel)
                }
            }
            if (error == ListeningError.MODEL_MISSING) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onClearError) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

@Composable
private fun InfoActionCard(
    icon: ImageVector,
    title: String,
    text: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
