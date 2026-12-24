package com.nsa.notes.data

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.security.SecureRandom

actual fun secureRandomBytes(n: Int): ByteArray = ByteArray(n).also { SecureRandom().nextBytes(it) }

actual fun platformHideInRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= 33) AndroidContext.activity?.setRecentsScreenshotEnabled(!hide)
}

private const val TITLE = "Locked notes"   // the app's own card above it already says "Confirm it's you"
private const val TEXT = "Use your fingerprint, face or phone lock to continue."

@Suppress("DEPRECATION")
@Composable
actual fun rememberDeviceAuth(): DeviceAuth {
    val pending = remember { arrayOfNulls<(AuthResult) -> Unit>(1) }
    // Android 9 and older have no prompt that also takes the PIN, so the system's own "confirm" page is used there.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = pending[0]; pending[0] = null
        cb?.invoke(if (r.resultCode == Activity.RESULT_OK) AuthResult.Ok else AuthResult.Cancelled)
    }
    return remember {
        object : DeviceAuth {
            private val app get() = AndroidContext.app
            private val keyguard get() = app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

            private var current: CancellationSignal? = null
            override fun cancel() { current?.cancel(); current = null }

            override fun kind(): AuthKind {
                if (!hasBiometrics()) return AuthKind.None
                val pm = app.packageManager
                val finger = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT); val face = pm.hasSystemFeature(PackageManager.FEATURE_FACE)
                return if (finger && !face) AuthKind.Fingerprint else if (face && !finger) AuthKind.Face else AuthKind.Any
            }

            override fun hasScreenLock() = keyguard.isDeviceSecure

            override fun hasBiometrics(): Boolean {
                if (Build.VERSION.SDK_INT < 29) return false
                val bm = app.getSystemService(BiometricManager::class.java) ?: return false
                val r = if (Build.VERSION.SDK_INT >= 30) bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) else bm.canAuthenticate()
                return r == BiometricManager.BIOMETRIC_SUCCESS
            }

            override fun phoneLock(onResult: (AuthResult) -> Unit) {
                val act = AndroidContext.activity
                if (!hasScreenLock() || act == null) { onResult(AuthResult.Failed); return }
                if (Build.VERSION.SDK_INT < 29) {
                    val intent = keyguard.createConfirmDeviceCredentialIntent(TITLE, TEXT)
                    if (intent == null) onResult(AuthResult.Failed) else { pending[0] = onResult; launcher.launch(intent) }
                    return
                }
                val b = BiometricPrompt.Builder(act).setTitle(TITLE)
                if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                else b.setDeviceCredentialAllowed(true)
                show(b, act, onResult)
            }

            override fun biometrics(onResult: (AuthResult) -> Unit) {
                val act = AndroidContext.activity
                if (!hasBiometrics() || act == null) { onResult(AuthResult.Failed); return }
                val b = BiometricPrompt.Builder(act).setTitle(TITLE)
                    .setNegativeButton("Use password", act.mainExecutor) { _, _ -> onResult(AuthResult.Cancelled) }
                show(b, act, onResult)
            }

            private fun show(b: BiometricPrompt.Builder, act: Activity, onResult: (AuthResult) -> Unit) {
                val signal = CancellationSignal().also { current = it }
                b.build().authenticate(signal, act.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(AuthResult.Ok)
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                        onResult(if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) AuthResult.Cancelled else AuthResult.Failed)
                })
            }
        }
    }
}
