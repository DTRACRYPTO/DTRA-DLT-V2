package com.example.ui

import android.app.Activity
import android.os.Build
import android.view.Window
import android.view.WindowManager

/**
 * Enforces OS-level anti-screenshot, anti-screen-recording, and Recents thumbnail blocking
 * (`FLAG_SECURE` + API 33+ `setRecentsScreenshotEnabled(false)`) for all message views and protected NFTs.
 */
object SecureWindowGuard {

    fun setScreenshotBlocked(activity: Activity?, blocked: Boolean) {
        if (activity == null) return
        val window = activity.window
        if (blocked) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                activity.setRecentsScreenshotEnabled(!blocked)
            }
        }
    }

    fun setDialogScreenshotBlocked(dialogWindow: Window?, blocked: Boolean) {
        if (dialogWindow == null) return
        if (blocked) {
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    fun isScreenshotBlocked(activity: Activity?): Boolean {
        val flags = activity?.window?.attributes?.flags ?: return false
        return (flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    }
}
