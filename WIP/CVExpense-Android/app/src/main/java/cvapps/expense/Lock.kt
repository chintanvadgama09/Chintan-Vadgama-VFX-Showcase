package cvapps.expense

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import cvapps.expense.data.t

/** Opens the app with the phone's own fingerprint, face or PIN. The app never sees any of them, only yes or no. */
object Lock {
    const val REQ = 41
    private var asking = false

    fun possible(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun ask(a: Activity, done: () -> Unit) {
        if (asking) return
        if (!possible(a)) { done(); return } // the phone's own lock was removed: there is nothing left to check against
        asking = true
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricPrompt.Builder(a).setTitle(t("lock.title")).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build()
                .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { asking = false; done() }
                    override fun onAuthenticationError(code: Int, msg: CharSequence?) { asking = false }
                })
        } else {
            onResult = done
            @Suppress("DEPRECATION") val i = a.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(t("lock.title"), null)
            @Suppress("DEPRECATION") if (i != null) a.startActivityForResult(i, REQ) else { asking = false; done() }
        }
    }
    private var onResult: (() -> Unit)? = null
    fun result(code: Int) { asking = false; if (code == Activity.RESULT_OK) onResult?.invoke(); onResult = null }

    /** Keeps amounts out of the recent-apps picture while the lock is on. */
    fun shield(a: Activity, on: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!on)
        else if (on) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
