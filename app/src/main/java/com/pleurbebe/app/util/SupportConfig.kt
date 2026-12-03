package com.pleurbebe.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.pleurbebe.app.R

object SupportConfig {
    const val SUPPORT_URL =
        "https://ip-185-170-214-51-161347.vps.hosted-by-mvps.net/pleur-bebe/soutenir/"

    fun open(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                context.getString(R.string.support_unavailable),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
