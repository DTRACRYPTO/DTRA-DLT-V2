package com.example.p2p

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Zero-permission helper to detect installed Tor (Orbot) / I2P companion apps, ask Orbot
 * to start its local SOCKS5 proxy (127.0.0.1:9050), or open Orbot's Google Play listing if missing.
 */
object OrbotHelper {
    const val ORBOT_PACKAGE = "org.torproject.android"
    const val I2P_PACKAGE = "net.i2p.android.router"
    const val ACTION_START_TOR = "org.torproject.android.intent.action.START"
    const val EXTRA_PACKAGE_NAME = "org.torproject.android.intent.extra.PACKAGE_NAME"
    const val ORBOT_PLAY_STORE_MARKET_URI = "market://details?id=$ORBOT_PACKAGE"
    const val ORBOT_PLAY_STORE_WEB_URL = "https://play.google.com/store/apps/details?id=$ORBOT_PACKAGE"

    fun isOrbotInstalled(context: Context): Boolean = isPackageInstalled(context, ORBOT_PACKAGE)

    fun isI2pInstalled(context: Context): Boolean = isPackageInstalled(context, I2P_PACKAGE)

    private fun isPackageInstalled(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)

    /**
     * Requests Orbot to start its Tor daemon and bind the local SOCKS5 proxy.
     * Returns true if the start broadcast was dispatched to Orbot.
     */
    fun requestStartOrbot(context: Context): Boolean {
        if (!isOrbotInstalled(context)) return false
        return runCatching {
            val intent = Intent(ACTION_START_TOR).apply {
                setPackage(ORBOT_PACKAGE)
                putExtra(EXTRA_PACKAGE_NAME, context.packageName)
            }
            context.sendBroadcast(intent)
            true
        }.getOrDefault(false)
    }

    /** Opens the Orbot companion app so the user can approve/connect Tor manually if needed. */
    fun openOrbotApp(context: Context): Boolean {
        if (!isOrbotInstalled(context)) return false
        return runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(ORBOT_PACKAGE)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: return false
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun buildOrbotPlayStoreIntents(): List<Intent> = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse(ORBOT_PLAY_STORE_MARKET_URI)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        Intent(Intent.ACTION_VIEW, Uri.parse(ORBOT_PLAY_STORE_WEB_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )

    /**
     * Opens Orbot's Google Play Store listing (`market://` first, falling back to browser HTTPS URL).
     * Returns true if an activity was launched to handle the Play Store download.
     */
    fun openOrbotPlayStore(context: Context): Boolean {
        for (intent in buildOrbotPlayStoreIntents()) {
            val started = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (started) return true
        }
        return false
    }
}
