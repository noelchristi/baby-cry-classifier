package com.pleurbebe.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.pleurbebe.app.R
import com.pleurbebe.app.model.BabyCryUiState
import com.pleurbebe.app.model.ListeningStatus

@Composable
fun StatusCard(uiState: BabyCryUiState) {
    val status = uiState.status
    val statusColor = when (status) {
        ListeningStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        ListeningStatus.LISTENING -> MaterialTheme.colorScheme.secondary
        ListeningStatus.CALM -> MaterialTheme.colorScheme.primary
        ListeningStatus.CRY -> MaterialTheme.colorScheme.secondary
        ListeningStatus.ERROR -> MaterialTheme.colorScheme.secondary
    }
    val containerColor = when (status) {
        ListeningStatus.IDLE -> MaterialTheme.colorScheme.surfaceVariant
        ListeningStatus.LISTENING -> MaterialTheme.colorScheme.surfaceVariant
        ListeningStatus.CALM -> MaterialTheme.colorScheme.primaryContainer
        ListeningStatus.CRY -> MaterialTheme.colorScheme.secondaryContainer
        ListeningStatus.ERROR -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when (status) {
        ListeningStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        ListeningStatus.LISTENING -> MaterialTheme.colorScheme.onSurfaceVariant
        ListeningStatus.CALM -> MaterialTheme.colorScheme.onPrimaryContainer
        ListeningStatus.CRY -> MaterialTheme.colorScheme.onSecondaryContainer
        ListeningStatus.ERROR -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconTint: Color = when (status) {
        ListeningStatus.IDLE -> MaterialTheme.colorScheme.onSurface
        ListeningStatus.LISTENING -> MaterialTheme.colorScheme.onSecondary
        ListeningStatus.CALM -> MaterialTheme.colorScheme.onPrimary
        ListeningStatus.CRY -> MaterialTheme.colorScheme.onSecondary
        ListeningStatus.ERROR -> MaterialTheme.colorScheme.onSecondary
    }
    val icon: ImageVector = when (status) {
        ListeningStatus.IDLE -> Icons.Filled.Hearing
        ListeningStatus.LISTENING -> Icons.Filled.Hearing
        ListeningStatus.CALM -> Icons.Filled.SentimentSatisfied
        ListeningStatus.CRY -> Icons.Filled.NotificationsActive
        ListeningStatus.ERROR -> Icons.Filled.Warning
    }
    val statusText = when (status) {
        ListeningStatus.IDLE -> "Prêt"
        ListeningStatus.LISTENING -> stringResource(R.string.status_listening)
        ListeningStatus.CALM -> stringResource(R.string.status_calm)
        ListeningStatus.CRY -> stringResource(R.string.status_cry)
        ListeningStatus.ERROR -> "Information"
    }
    val subtitle = when {
        status == ListeningStatus.LISTENING && uiState.remainingSeconds > 0 ->
            stringResource(R.string.analysis_remaining, uiState.remainingSeconds)
        status == ListeningStatus.LISTENING -> stringResource(R.string.status_listening_subtitle)
        status == ListeningStatus.CALM -> stringResource(R.string.status_calm_subtitle)
        status == ListeningStatus.CRY -> stringResource(R.string.status_cry_subtitle)
        status == ListeningStatus.ERROR -> stringResource(R.string.status_error_subtitle)
        else -> stringResource(R.string.status_idle_subtitle)
    }

    val pulseTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val scale = if (uiState.isListening) pulse else 1f

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .background(statusColor.copy(alpha = 0.16f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .background(statusColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(Modifier.width(18.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.headlineSmall,
                        color = contentColor,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                            stateDescription = statusText
                        }
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.82f)
                    )
                }
            }

            if (uiState.isListening) {
                Spacer(Modifier.size(18.dp))
                LinearProgressIndicator(
                    progress = { uiState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            CircleShape
                        ),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
                )
                Spacer(Modifier.size(8.dp))
                PrivacyBadges(contentColor)
            } else {
                Spacer(Modifier.size(12.dp))
                PrivacyBadges(contentColor)
            }
        }
    }
}

@Composable
private fun PrivacyBadges(contentColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.72f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.offline_badge),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.72f)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(MaterialTheme.colorScheme.secondary, CircleShape)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = stringResource(R.string.ai_badge),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.86f)
        )
    }
}
