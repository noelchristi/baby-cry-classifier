package com.pleurbebe.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SentimentDissatisfied
import androidx.compose.material.icons.filled.Sick
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.pleurbebe.app.R
import com.pleurbebe.app.model.Cause

fun causeIcon(cause: Cause?): ImageVector = when (cause) {
    Cause.HUNGRY -> Icons.Filled.Restaurant
    Cause.TIRED -> Icons.Filled.Bedtime
    Cause.BELLY_PAIN -> Icons.Filled.Sick
    Cause.BURPING -> Icons.Filled.Air
    Cause.DISCOMFORT -> Icons.Filled.SentimentDissatisfied
    null -> Icons.AutoMirrored.Filled.HelpOutline
}

@Composable
fun causeLabel(cause: Cause?): String = when (cause) {
    Cause.HUNGRY -> stringResource(R.string.cause_hungry)
    Cause.TIRED -> stringResource(R.string.cause_tired)
    Cause.BELLY_PAIN -> stringResource(R.string.cause_belly_pain)
    Cause.BURPING -> stringResource(R.string.cause_burping)
    Cause.DISCOMFORT -> stringResource(R.string.cause_discomfort)
    null -> stringResource(R.string.cause_unknown)
}

@Composable
fun categoryLabel(label: String, cause: Cause?): String = when {
    label == "no_cry" -> stringResource(R.string.no_cry)
    cause != null -> causeLabel(cause)
    else -> label
}
