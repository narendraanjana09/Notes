@file:OptIn(ExperimentalForeignApi::class)

package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.LocalAuthentication.LABiometryTypeFaceID
import platform.LocalAuthentication.LABiometryTypeTouchID
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAErrorUserCancel
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthenticationWithBiometrics
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun secureRandomBytes(n: Int): ByteArray {
    val out = ByteArray(n)
    val status = out.usePinned { SecRandomCopyBytes(kSecRandomDefault, n.toULong(), it.addressOf(0)) }
    check(status == 0) { "No secure random numbers available" }
    return out
}

/** iOS takes its app-switcher picture after the app goes inactive; App covers locked notes at that moment instead. */
actual fun platformHideInRecents(hide: Boolean) {}

@Composable
actual fun rememberDeviceAuth(): DeviceAuth = remember {
    object : DeviceAuth {
        private var current: LAContext? = null
        override fun kind(): AuthKind {
            val ctx = LAContext()
            if (!ctx.canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics.toLong(), null)) return AuthKind.None
            return when (ctx.biometryType) { LABiometryTypeFaceID -> AuthKind.Face; LABiometryTypeTouchID -> AuthKind.Fingerprint; else -> AuthKind.Any }
        }
        override fun cancel() { current?.invalidate(); current = null }
        override fun hasScreenLock() = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication.toLong(), null)
        override fun hasBiometrics() = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics.toLong(), null)
        override fun phoneLock(onResult: (AuthResult) -> Unit) = run(LAPolicyDeviceOwnerAuthentication.toLong(), onResult)
        override fun biometrics(onResult: (AuthResult) -> Unit) = run(LAPolicyDeviceOwnerAuthenticationWithBiometrics.toLong(), onResult)

        private fun run(policy: Long, onResult: (AuthResult) -> Unit) {
            val ctx = LAContext()
            if (policy == LAPolicyDeviceOwnerAuthenticationWithBiometrics.toLong()) ctx.localizedFallbackTitle = ""   // the app's own password is the fallback
            if (!ctx.canEvaluatePolicy(policy, null)) { onResult(AuthResult.Failed); return }
            current = ctx
            ctx.evaluatePolicy(policy, "Open your locked notes") { ok, error ->
                val r = when { ok -> AuthResult.Ok; error?.code == LAErrorUserCancel.toLong() -> AuthResult.Cancelled; else -> AuthResult.Failed }
                dispatch_async(dispatch_get_main_queue()) { onResult(r) }
            }
        }
    }
}
