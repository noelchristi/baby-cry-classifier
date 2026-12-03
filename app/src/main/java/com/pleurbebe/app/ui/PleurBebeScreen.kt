package com.pleurbebe.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.pleurbebe.app.R
import com.pleurbebe.app.model.BabyCryUiState
import com.pleurbebe.app.model.CategoryScore
import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.DetectionEvent
import com.pleurbebe.app.model.ListeningStatus
import com.pleurbebe.app.model.PermissionState
import com.pleurbebe.app.ui.components.CauseCard
import com.pleurbebe.app.ui.components.DisclaimerCard
import com.pleurbebe.app.ui.components.ErrorCard
import com.pleurbebe.app.ui.components.HistoryCard
import com.pleurbebe.app.ui.components.InfoDialog
import com.pleurbebe.app.ui.components.MedicalFooter
import com.pleurbebe.app.ui.components.NotificationWarningCard
import com.pleurbebe.app.ui.components.PermissionCard
import com.pleurbebe.app.ui.components.ScoresCard
import com.pleurbebe.app.ui.components.StatusCard
import com.pleurbebe.app.ui.components.SupportCard
import com.pleurbebe.app.ui.components.TermsDialog
import com.pleurbebe.app.ui.theme.PleurBebeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PleurBebeScreen(
    uiState: BabyCryUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestNotification: () -> Unit,
    onClearError: () -> Unit,
    onSupport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showInfoDialog by rememberSaveable { mutableStateOf(false) }
    var showTermsDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                actions = {
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = stringResource(R.string.info_content_description),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = { MedicalFooter() }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            StatusCard(uiState)
            ListeningButton(uiState = uiState, onStart = onStart, onStop = onStop)
            PermissionCard(
                uiState = uiState,
                onRequestMicrophone = onRequestMicrophone,
                onOpenSettings = onOpenSettings
            )
            ErrorCard(
                uiState = uiState,
                onRetry = onStart,
                onRequestMicrophone = onRequestMicrophone,
                onOpenSettings = onOpenSettings,
                onClearError = onClearError
            )
            CauseCard(uiState)
            DisclaimerCard()
            ScoresCard(uiState)
            HistoryCard(uiState.history)
            SupportCard(onSupport = onSupport)
            NotificationWarningCard(
                uiState = uiState,
                onRequestNotification = onRequestNotification
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showInfoDialog) {
        InfoDialog(
            onDismiss = { showInfoDialog = false },
            onShowTerms = {
                showInfoDialog = false
                showTermsDialog = true
            }
        )
    }
    if (showTermsDialog) {
        TermsDialog(onDismiss = { showTermsDialog = false })
    }
}

@Composable
private fun ListeningButton(
    uiState: BabyCryUiState,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val permanentlyDenied = uiState.permissionState == PermissionState.PERMANENTLY_DENIED

    if (uiState.isListening) {
        Button(
            onClick = onStop,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        ) {
            Icon(imageVector = Icons.Filled.Stop, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.stop_listening),
                style = MaterialTheme.typography.titleMedium
            )
        }
    } else {
        val label = if (uiState.resultReady) {
            stringResource(R.string.new_analysis)
        } else {
            stringResource(R.string.start_listening)
        }
        val icon = if (uiState.resultReady) Icons.Filled.Refresh else Icons.Filled.PlayArrow
        Button(
            onClick = onStart,
            enabled = !permanentlyDenied,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private val previewCryState = BabyCryUiState(
    status = ListeningStatus.CRY,
    isListening = false,
    isStable = true,
    isCry = true,
    cause = Cause.HUNGRY,
    causeConfidence = 0.82f,
    cryConfidence = 0.93f,
    topK = listOf(
        CategoryScore("hungry", Cause.HUNGRY, 0.82f),
        CategoryScore("tired", Cause.TIRED, 0.09f),
        CategoryScore("no_cry", null, 0.04f)
    ),
    history = listOf(
        DetectionEvent(1, System.currentTimeMillis() - 42_000, Cause.HUNGRY, 0.78f),
        DetectionEvent(2, System.currentTimeMillis() - 12_000, Cause.TIRED, 0.71f)
    ),
    permissionState = PermissionState.GRANTED,
    notificationPermissionWarning = false,
    error = null,
    progress = 1f,
    remainingSeconds = 0,
    resultReady = true
)

@Preview(name = "Résultat — clair", showBackground = true)
@Composable
private fun PreviewCryLight() {
    PleurBebeTheme(darkTheme = false, dynamicColor = false) {
        PleurBebeScreen(
            uiState = previewCryState,
            onStart = {},
            onStop = {},
            onRequestMicrophone = {},
            onOpenSettings = {},
            onRequestNotification = {},
            onClearError = {},
            onSupport = {}
        )
    }
}

@Preview(
    name = "Résultat — sombre",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun PreviewCryDark() {
    PleurBebeTheme(darkTheme = true, dynamicColor = false) {
        PleurBebeScreen(
            uiState = previewCryState,
            onStart = {},
            onStop = {},
            onRequestMicrophone = {},
            onOpenSettings = {},
            onRequestNotification = {},
            onClearError = {},
            onSupport = {}
        )
    }
}
