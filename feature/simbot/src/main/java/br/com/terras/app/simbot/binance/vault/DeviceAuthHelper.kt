package br.com.terras.app.simbot.binance.vault

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent

/**
 * Lightweight system authentication helper using KeyguardManager device credential confirmation
 * (biometric, PIN, pattern, or password) without requiring extra FragmentActivity boilerplate.
 */
object DeviceAuthHelper {
    @Suppress("DEPRECATION")
    fun createConfirmCredentialIntent(
        context: Context,
        title: String,
        description: String
    ): Intent? {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        if (!km.isDeviceSecure) return null
        return km.createConfirmDeviceCredentialIntent(title, description)
    }

    fun isDeviceSecure(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }
}
