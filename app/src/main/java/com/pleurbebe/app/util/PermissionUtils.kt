package com.pleurbebe.app.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

object PermissionUtils {
    private const val PREFS = "permission_prefs"
    private const val KEY_MIC_REQUESTED = "mic_requested"
    private const val KEY_NOTIFICATION_REQUESTED = "notification_requested"

    fun hasMicrophonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun shouldShowMicrophoneRationale(activity: Activity): Boolean {
        return ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.RECORD_AUDIO
        )
    }

    fun hasRequestedMicrophone(context: Context): Boolean {
        return preferences(context).getBoolean(KEY_MIC_REQUESTED, false)
    }

    fun markMicrophoneRequested(context: Context) {
        preferences(context).edit().putBoolean(KEY_MIC_REQUESTED, true).apply()
    }

    fun hasRequestedNotification(context: Context): Boolean {
        return preferences(context).getBoolean(KEY_NOTIFICATION_REQUESTED, false)
    }

    fun markNotificationRequested(context: Context) {
        preferences(context).edit().putBoolean(KEY_NOTIFICATION_REQUESTED, true).apply()
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun preferences(context: Context) = context.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE
    )
}
