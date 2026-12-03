package com.pleurbebe.app.util

import android.content.Context

/** Mémorise localement la version des conditions acceptée par l'utilisateur. */
object TermsPreferences {
    const val CURRENT_VERSION = 1

    private const val PREFS = "terms_preferences"
    private const val KEY_VERSION = "accepted_version"

    fun isAccepted(context: Context): Boolean {
        return preferences(context).getInt(KEY_VERSION, 0) >= CURRENT_VERSION
    }

    fun accept(context: Context) {
        preferences(context).edit().putInt(KEY_VERSION, CURRENT_VERSION).apply()
    }

    private fun preferences(context: Context) = context.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE
    )
}
