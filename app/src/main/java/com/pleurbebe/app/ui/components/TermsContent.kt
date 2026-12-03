package com.pleurbebe.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pleurbebe.app.R

@Composable
fun TermsContent(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.terms_intro),
            style = MaterialTheme.typography.bodyLarge
        )
        TermsSection(
            title = stringResource(R.string.terms_ai_title),
            body = stringResource(R.string.terms_ai)
        )
        TermsSection(
            title = stringResource(R.string.terms_medical_title),
            body = stringResource(R.string.terms_medical)
        )
        TermsSection(
            title = stringResource(R.string.terms_privacy_title),
            body = stringResource(R.string.terms_privacy)
        )
        TermsSection(
            title = stringResource(R.string.terms_usage_title),
            body = stringResource(R.string.terms_usage)
        )
        TermsSection(
            title = stringResource(R.string.terms_support_title),
            body = stringResource(R.string.terms_support)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.terms_version),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TermsSection(title: String, body: String) {
    Spacer(Modifier.height(22.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
}
