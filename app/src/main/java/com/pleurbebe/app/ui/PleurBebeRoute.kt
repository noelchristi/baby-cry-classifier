package com.pleurbebe.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pleurbebe.app.util.PermissionUtils
import com.pleurbebe.app.util.SupportConfig
import com.pleurbebe.app.util.TermsPreferences
import com.pleurbebe.app.viewmodel.MainViewModel

@Composable
fun PleurBebeRoute(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingStart by rememberSaveable { mutableStateOf(false) }
    var termsAccepted by rememberSaveable {
        mutableStateOf(TermsPreferences.isAccepted(context))
    }

    val microphoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.updateMicrophonePermission(granted = true, permanentlyDenied = false)
            if (pendingStart) {
                pendingStart = false
                viewModel.startListening()
            }
        } else {
            val permanentlyDenied = activity != null &&
                PermissionUtils.hasRequestedMicrophone(context) &&
                !PermissionUtils.shouldShowMicrophoneRationale(activity)
            viewModel.updateMicrophonePermission(
                granted = false,
                permanentlyDenied = permanentlyDenied
            )
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationPermissionWarning(!granted)
    }

    if (!termsAccepted) {
        TermsScreen(
            onAccept = {
                TermsPreferences.accept(context)
                termsAccepted = true
            }
        )
        return
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (PermissionUtils.hasMicrophonePermission(context)) {
            viewModel.updateMicrophonePermission(granted = true, permanentlyDenied = false)
            if (pendingStart) {
                pendingStart = false
                viewModel.startListening()
            }
        } else if (PermissionUtils.hasRequestedMicrophone(context)) {
            val permanentlyDenied = activity != null &&
                !PermissionUtils.shouldShowMicrophoneRationale(activity)
            viewModel.updateMicrophonePermission(
                granted = false,
                permanentlyDenied = permanentlyDenied
            )
        }

        val notificationsGranted = PermissionUtils.hasNotificationPermission(context)
        val shouldWarn = !notificationsGranted &&
            PermissionUtils.hasRequestedNotification(context)
        viewModel.setNotificationPermissionWarning(shouldWarn)
    }

    PleurBebeScreen(
        uiState = uiState,
        onStart = {
            if (PermissionUtils.hasMicrophonePermission(context)) {
                viewModel.startListening()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionUtils.hasNotificationPermission(context)
                ) {
                    PermissionUtils.markNotificationRequested(context)
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                pendingStart = true
                PermissionUtils.markMicrophoneRequested(context)
                microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onStop = viewModel::stopListening,
        onRequestMicrophone = {
            pendingStart = true
            PermissionUtils.markMicrophoneRequested(context)
            microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        onOpenSettings = { PermissionUtils.openAppSettings(context) },
        onRequestNotification = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionUtils.markNotificationRequested(context)
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onClearError = viewModel::clearError,
        onSupport = { SupportConfig.open(context) }
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
